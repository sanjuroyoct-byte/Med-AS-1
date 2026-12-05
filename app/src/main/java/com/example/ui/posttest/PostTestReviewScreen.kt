package com.example.ui.posttest

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.academic.AcademicDateUtils
import com.example.data.pdf.PostTestReportPdfExporter
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.MistakeMasteryStatus
import com.example.domain.model.MistakeNotebookEntry
import com.example.domain.model.PostTestPerformanceAnalysis
import com.example.domain.model.PostTestReviewBundle
import com.example.domain.model.QuestionAiEvaluation
import com.example.ui.components.AnswerPaperSheetViewer
import com.example.ui.components.AnswerPaperViewMode
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.formatMarks

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostTestReviewScreen(
    viewModel: PostTestReviewViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var retryTargetEntry by remember { mutableStateOf<MistakeNotebookEntry?>(null) }
    var revisionTargetEntry by remember { mutableStateOf<MistakeNotebookEntry?>(null) }
    var pdfExportStatus by remember { mutableStateOf<String?>(null) }

    val exportExamPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val bundle = state.activeBundle ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            val res = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    PostTestReportPdfExporter.exportToStream(bundle, stream).getOrThrow()
                } ?: error("Unable to open PDF output stream.")
            }
            pdfExportStatus = res.fold(
                onSuccess = { pages -> "MED SIGN Examination Report PDF exported ($pages page(s))." },
                onFailure = { err -> err.message ?: "PDF export failed." }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (state.isParentReadOnly) "Published Post-Test Review" else "Post-Test Review & Mistakes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.isParentReadOnly) {
                                "MED SIGN · Guardian Read-Only • Admin-Approved Results Only"
                            } else {
                                "MED SIGN · Official Marks, Answer Sheets & Mistake Notebook"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val activeBundle = state.activeBundle
                    if (activeBundle != null && activeBundle.submission.isPublishedToStudent) {
                        IconButton(
                            onClick = {
                                val safeReceipt = activeBundle.submission.receiptCode
                                    .replace(Regex("[^A-Za-z0-9_-]"), "_")
                                    .ifBlank { activeBundle.submission.id }
                                exportExamPdfLauncher.launch("MED_SIGN_Exam_Report_${safeReceipt}.pdf")
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureAsPdf,
                                contentDescription = "Export MED SIGN Examination PDF Report",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Parent strict read-only banner
            if (state.isParentReadOnly) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Authorized Parent View (Read-Only): Only Administrator-approved & published results and answer sheets are shown. Provisional AI evaluations are never exposed.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Status / feedback banners
            (pdfExportStatus ?: state.feedbackMessage)?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearMessages) { Text("Dismiss") }
                    }
                }
            }
            state.errorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearMessages) { Text("Close") }
                    }
                }
            }

            // 5-Section Navigation Tab Bar
            ScrollableTabRow(
                selectedTabIndex = PostTestReviewTab.entries.indexOf(state.selectedTab),
                edgePadding = 12.dp
            ) {
                PostTestReviewTab.entries.forEach { tab ->
                    val badgeCount = when (tab) {
                        PostTestReviewTab.MISTAKE_NOTEBOOK ->
                            state.mistakeNotebook.count { it.masteryStatus != MistakeMasteryStatus.MASTERED }
                        PostTestReviewTab.TEST_RESULTS -> state.publishedSubmissions.size
                        else -> 0
                    }
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = if (badgeCount > 0) "${tab.label} ($badgeCount)" else tab.label,
                                fontWeight = if (state.selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            // Published test switcher (shown on Test Results, Answer Paper, Question Review tabs)
            if (state.selectedTab in setOf(
                    PostTestReviewTab.TEST_RESULTS,
                    PostTestReviewTab.ANSWER_PAPER,
                    PostTestReviewTab.QUESTION_REVIEW
                ) && state.publishedSubmissions.size > 1
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.publishedSubmissions.forEach { sub ->
                        FilterChip(
                            selected = sub.id == state.selectedSubmissionId,
                            onClick = { viewModel.selectSubmission(sub.id) },
                            label = {
                                Text(
                                    text = "${sub.subjectName}: ${sub.assessmentTitle}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Tab Body
            when (state.selectedTab) {
                PostTestReviewTab.TEST_RESULTS -> TestResultsOverviewTab(
                    publishedSubmissions = state.publishedSubmissions,
                    selectedSubmissionId = state.selectedSubmissionId,
                    bundle = state.activeBundle,
                    isLoading = state.isLoadingBundle,
                    isParentReadOnly = state.isParentReadOnly,
                    onSelectSubmission = viewModel::selectSubmission,
                    onOpenAnswerPaper = { viewModel.selectTab(PostTestReviewTab.ANSWER_PAPER) },
                    onOpenQuestionReview = { viewModel.selectTab(PostTestReviewTab.QUESTION_REVIEW) },
                    onOpenMistakeNotebook = { viewModel.selectTab(PostTestReviewTab.MISTAKE_NOTEBOOK) }
                )

                PostTestReviewTab.ANSWER_PAPER -> AnswerPaperTab(
                    bundle = state.activeBundle,
                    isLoading = state.isLoadingBundle,
                    isParentReadOnly = state.isParentReadOnly
                )

                PostTestReviewTab.QUESTION_REVIEW -> QuestionWiseReviewTab(
                    bundle = state.activeBundle,
                    isLoading = state.isLoadingBundle,
                    isParentReadOnly = state.isParentReadOnly,
                    mistakeEntries = state.mistakeNotebook,
                    onOpenRetry = { entry -> retryTargetEntry = entry }
                )

                PostTestReviewTab.MISTAKE_NOTEBOOK -> MistakeNotebookTab(
                    entries = state.mistakeNotebook,
                    statusFilter = state.mistakeStatusFilter,
                    subjectFilter = state.mistakeSubjectFilter,
                    isParentReadOnly = state.isParentReadOnly,
                    onStatusFilterChange = viewModel::setMistakeStatusFilter,
                    onSubjectFilterChange = viewModel::setMistakeSubjectFilter,
                    onRetryQuestion = { entry -> retryTargetEntry = entry },
                    onEditRevision = { entry -> revisionTargetEntry = entry }
                )

                PostTestReviewTab.PERFORMANCE_ANALYSIS -> PerformanceAnalysisTab(
                    analysis = state.performanceAnalysis,
                    isParentReadOnly = state.isParentReadOnly,
                    onOpenSubmission = { subId ->
                        viewModel.selectSubmission(subId)
                        viewModel.selectTab(PostTestReviewTab.TEST_RESULTS)
                    }
                )
            }
        }
    }

    // Student-only Wrong-Question Retry Dialog
    val retryEntry = retryTargetEntry
    if (retryEntry != null && !state.isParentReadOnly) {
        WrongQuestionRetryDialog(
            entry = retryEntry,
            isSubmitting = state.isSubmittingAction,
            onDismiss = { retryTargetEntry = null },
            onSubmit = { answer, covered, reflection, mastered ->
                viewModel.submitMistakeRetry(
                    entryId = retryEntry.entryId,
                    retryAnswerText = answer,
                    coveredMissingPoints = covered,
                    reflectionNote = reflection,
                    markMastered = mastered
                )
                retryTargetEntry = null
            }
        )
    }

    // Student-only Revision Status & Personal Notes Dialog
    val revEntry = revisionTargetEntry
    if (revEntry != null && !state.isParentReadOnly) {
        RevisionTrackingDialog(
            entry = revEntry,
            isSubmitting = state.isSubmittingAction,
            onDismiss = { revisionTargetEntry = null },
            onSave = { status, notes ->
                viewModel.updateMistakeRevision(
                    entryId = revEntry.entryId,
                    masteryStatus = status,
                    personalNotes = notes,
                    incrementRevision = true
                )
                revisionTargetEntry = null
            }
        )
    }
}

@Composable
private fun TestResultsOverviewTab(
    publishedSubmissions: List<AssessmentSubmission>,
    selectedSubmissionId: String?,
    bundle: PostTestReviewBundle?,
    isLoading: Boolean,
    isParentReadOnly: Boolean,
    onSelectSubmission: (String) -> Unit,
    onOpenAnswerPaper: () -> Unit,
    onOpenQuestionReview: () -> Unit,
    onOpenMistakeNotebook: () -> Unit
) {
    if (publishedSubmissions.isEmpty()) {
        EmptyPostTestState(
            title = "No Published Test Results Yet",
            subtitle = if (isParentReadOnly) {
                "Published daily theory tests and formal examinations will appear here as soon as the Administrator approves and publishes them. Provisional AI evaluations remain private until approval."
            } else {
                "Once your submitted Daily Theory Test or Formal Examination is reviewed, approved, and published by the Administrator, your official score, evaluated answer paper, question-wise mistake analysis, and Mistake Notebook will unlock here."
            }
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (bundle != null) {
            item {
                val sub = bundle.submission
                val finalMarks = sub.finalApprovedMarks ?: sub.adminReview?.totalFinalMarks ?: 0.0
                val maxMarks = sub.maxMarks.toDouble().coerceAtLeast(1.0)
                val pct = ((finalMarks / maxMarks) * 100.0).toInt().coerceIn(0, 100)
                val passed = finalMarks >= bundle.passingMarks.toDouble()

                MedAsSurfaceCard(
                    containerColor = if (passed) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                    borderColor = if (passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${sub.assessmentKind.label} • ${sub.subjectName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = sub.assessmentTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Approved by ${sub.adminReview?.reviewerName?.ifBlank { "Administrator" } ?: "Administrator"} • v${sub.evaluationVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val pubTime = sub.publishedAtEpochMs ?: sub.adminReview?.publishedAtEpochMs
                            if (pubTime != null) {
                                Text(
                                    text = "Published: ${AcademicDateUtils.formatDateTime(pubTime)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${formatMarks(finalMarks)} / ${sub.maxMarks}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "$pct% • ${if (passed) "PASS" else "NEEDS WORK"}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatBadgePill("Questions", "${bundle.questions.size}", Modifier.weight(1f))
                        StatBadgePill("Sheets", "${sub.uploadedSheets.size}", Modifier.weight(1f))
                        StatBadgePill("Mistakes", "${bundle.mistakeEntries.size}", Modifier.weight(1f))
                    }

                    sub.adminReview?.overallAdminRemarks?.takeIf { it.isNotBlank() }?.let { remarks ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Administrator Approval Remarks",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(text = remarks, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    sub.aiEvaluation?.overallSummary?.takeIf { it.isNotBlank() }?.let { summary ->
                        Text(
                            text = "Evaluation Summary: $summary",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onOpenAnswerPaper, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Answer Paper")
                        }
                        OutlinedButton(onClick = onOpenQuestionReview, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Q-by-Q Review")
                        }
                    }
                    if (bundle.mistakeEntries.isNotEmpty()) {
                        OutlinedButton(onClick = onOpenMistakeNotebook, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isParentReadOnly) "Inspect ${bundle.mistakeEntries.size} Flagged Mistake(s)"
                                else "Open Mistake Notebook & Retry (${bundle.mistakeEntries.size})"
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "All Published Assessments (${publishedSubmissions.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(publishedSubmissions, key = { it.id }) { sub ->
            val selected = sub.id == selectedSubmissionId
            val awarded = sub.finalApprovedMarks ?: sub.adminReview?.totalFinalMarks ?: 0.0
            val pct = ((awarded / sub.maxMarks.coerceAtLeast(1).toDouble()) * 100.0).toInt().coerceIn(0, 100)
            MedAsSurfaceCard(
                modifier = Modifier.clickable { onSelectSubmission(sub.id) },
                borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sub.assessmentTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${sub.subjectName} • ${sub.assessmentKind.label} • ${AcademicDateUtils.formatEpochDay(sub.scheduledDateEpochDay, "dd MMM yyyy")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Receipt: ${sub.receiptCode.ifBlank { sub.id }} • ${sub.uploadedSheets.size} sheet(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${formatMarks(awarded)}/${sub.maxMarks}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnswerPaperTab(
    bundle: PostTestReviewBundle?,
    isLoading: Boolean,
    isParentReadOnly: Boolean
) {
    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (bundle == null) {
        EmptyPostTestState(
            title = "No Answer Paper Selected",
            subtitle = "Select a published test result to inspect original uploaded handwritten sheets, PDFs, and evaluated annotations."
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AnswerPaperSheetViewer(
                submission = bundle.submission,
                questions = bundle.questions,
                hideProvisionalMarks = isParentReadOnly,
                showModeToggle = true,
                initialMode = AnswerPaperViewMode.ORIGINAL
            )
        }
    }
}

@Composable
private fun QuestionWiseReviewTab(
    bundle: PostTestReviewBundle?,
    isLoading: Boolean,
    isParentReadOnly: Boolean,
    mistakeEntries: List<MistakeNotebookEntry>,
    onOpenRetry: (MistakeNotebookEntry) -> Unit
) {
    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (bundle == null) {
        EmptyPostTestState(
            title = "No Question-wise Review Available",
            subtitle = "Published evaluations will display original questions, your original submitted answers, rubric marks, mistakes, model answers, and study guidance here."
        )
        return
    }

    val sub = bundle.submission
    val aiById = remember(sub.aiEvaluation) {
        sub.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
    }
    val overrideById = remember(sub.adminReview) {
        sub.adminReview?.questionOverrides?.associateBy { it.questionId }.orEmpty()
    }
    val answerById = remember(sub.answers) { sub.answers.associateBy { it.questionId } }
    val mistakeByQuestionId = remember(mistakeEntries, sub.id) {
        mistakeEntries.filter { it.submissionId == sub.id }.associateBy { it.questionId }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(bundle.questions, key = { _, q -> q.id }) { idx, question ->
            val qAi = aiById[question.id]
            val qOv = overrideById[question.id]
            val qAns = answerById[question.id]
            val awardedMarks = qOv?.finalApprovedMarks ?: qAi?.aiMarksAwarded ?: 0.0
            val mistakeEntry = mistakeByQuestionId[question.id]

            DetailedQuestionEvaluationCard(
                index = idx + 1,
                question = question,
                originalTypedAnswer = qAns?.typedAnswer.orEmpty(),
                attachedSheetsCount = qAns?.attachedPages?.size ?: 0,
                awardedMarks = awardedMarks,
                adminRemarks = qOv?.adminRemarks.orEmpty(),
                aiEval = qAi,
                mistakeEntry = mistakeEntry,
                isParentReadOnly = isParentReadOnly,
                onOpenRetry = onOpenRetry
            )
        }
    }
}

@Composable
private fun DetailedQuestionEvaluationCard(
    index: Int,
    question: AssessmentQuestion,
    originalTypedAnswer: String,
    attachedSheetsCount: Int,
    awardedMarks: Double,
    adminRemarks: String,
    aiEval: QuestionAiEvaluation?,
    mistakeEntry: MistakeNotebookEntry?,
    isParentReadOnly: Boolean,
    onOpenRetry: (MistakeNotebookEntry) -> Unit
) {
    MedAsSurfaceCard {
        // Question header + official awarded marks
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Question $index • ${question.resolvedType.label} • ${question.topicTitle.ifBlank { question.subjectName }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = question.questionText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "${formatMarks(awardedMarks)} / ${question.maxMarks}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Student's Original Submitted Answer
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Original Submitted Answer",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = originalTypedAnswer.ifBlank {
                        aiEval?.extractedHandwrittenText?.takeIf { it.isNotBlank() }?.let { "[OCR from handwritten sheet]\n$it" }
                            ?: "(Submitted on attached handwritten sheet / PDF)"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                if (attachedSheetsCount > 0) {
                    Text(
                        text = "$attachedSheetsCount handwritten sheet(s) attached — view in Answer Paper tab.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (adminRemarks.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Examiner / Administrator Remarks",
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
                Text(
                    text = "Rubric-Based Mark Allocation",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                aiEval.rubricBreakdown.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.criterionTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            if (r.justification.isNotBlank()) {
                                Text(r.justification, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            text = "${formatMarks(r.awardedMarks)}/${formatMarks(r.maxMarks)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (aiEval.correctPoints.isNotEmpty()) {
                FeedbackBulletSection("Correct Points", aiEval.correctPoints, isError = false)
            }
            if (aiEval.equivalentWordingAccepted.isNotEmpty()) {
                FeedbackBulletSection("Equivalent Medical Wording Credited", aiEval.equivalentWordingAccepted, isError = false)
            }
            if (aiEval.missingPoints.isNotEmpty()) {
                FeedbackBulletSection("Missing Concepts / Points", aiEval.missingPoints, isError = true)
            }
            if (aiEval.incorrectStatements.isNotEmpty()) {
                FeedbackBulletSection("Incorrect Statements / Factual Errors", aiEval.incorrectStatements, isError = true)
            }
            if (aiEval.contradictions.isNotEmpty()) {
                FeedbackBulletSection("Internal Contradictions", aiEval.contradictions, isError = true)
            }
            if (aiEval.irrelevantContent.isNotEmpty()) {
                FeedbackBulletSection("Irrelevant / Off-Topic Content", aiEval.irrelevantContent, isError = true)
            }

            if (aiEval.detailedExplanation.isNotBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Detailed AI Mistake Explanation",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(text = aiEval.detailedExplanation, style = MaterialTheme.typography.bodySmall)
            }
            if (aiEval.deductionExplanation.isNotBlank()) {
                Text(
                    text = "Transparent Mark Deduction Basis: ${aiEval.deductionExplanation}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (aiEval.medicalTerminologyNote.isNotBlank()) {
                Text(
                    text = "Medical Terminology Note: ${aiEval.medicalTerminologyNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (aiEval.unreadableFlags.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Unreadable Handwriting Flagged: ${aiEval.unreadableFlags.joinToString("; ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            val modelAns = aiEval.modelAnswer.ifBlank { question.modelAnswer }
            if (modelAns.isNotBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text("Structured MBBS Model Answer", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Text(text = modelAns, style = MaterialTheme.typography.bodySmall)
                val ref = aiEval.textbookReference.ifBlank { question.textbookReference }
                if (ref.isNotBlank()) {
                    Text(
                        text = "Standard Reference: $ref",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (aiEval.improvementSuggestions.isNotEmpty()) {
                FeedbackBulletSection("Actionable Improvement Suggestions", aiEval.improvementSuggestions, isError = false)
            }
        }

        // Student-only Wrong-Question Retry CTA
        if (!isParentReadOnly && mistakeEntry != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mistake Status: ${mistakeEntry.masteryStatus.label} (${mistakeEntry.retryAttempts.size} retries)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = { onOpenRetry(mistakeEntry) }) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry Question")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MistakeNotebookTab(
    entries: List<MistakeNotebookEntry>,
    statusFilter: MistakeMasteryStatus?,
    subjectFilter: String,
    isParentReadOnly: Boolean,
    onStatusFilterChange: (MistakeMasteryStatus?) -> Unit,
    onSubjectFilterChange: (String) -> Unit,
    onRetryQuestion: (MistakeNotebookEntry) -> Unit,
    onEditRevision: (MistakeNotebookEntry) -> Unit
) {
    if (entries.isEmpty()) {
        EmptyPostTestState(
            title = "Mistake Notebook is Empty",
            subtitle = "Questions with deducted marks, missing MBBS concepts, or factual errors from officially published tests are automatically collected here for targeted revision and retry."
        )
        return
    }

    val subjects = remember(entries) { listOf("ALL") + entries.map { it.subjectName }.distinct().sorted() }
    val filtered = remember(entries, statusFilter, subjectFilter) {
        entries.filter { entry ->
            val matchStatus = statusFilter == null || entry.masteryStatus == statusFilter
            val matchSubject = subjectFilter == "ALL" || entry.subjectName.equals(subjectFilter, ignoreCase = true)
            matchStatus && matchSubject
        }
    }

    val masteredCount = entries.count { it.masteryStatus == MistakeMasteryStatus.MASTERED }
    val activeCount = entries.size - masteredCount

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mistake Notebook & Revision Tracker",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$activeCount active for revision • $masteredCount mastered (${entries.size} total)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${((masteredCount * 100.0) / entries.size.coerceAtLeast(1)).toInt()}%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { (masteredCount.toFloat() / entries.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { onStatusFilterChange(null) },
                    label = { Text("All (${entries.size})") }
                )
                MistakeMasteryStatus.entries.forEach { st ->
                    val count = entries.count { it.masteryStatus == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { onStatusFilterChange(st) },
                        label = { Text("${st.label} ($count)") }
                    )
                }
            }
            if (subjects.size > 2) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subjects.forEach { subj ->
                        FilterChip(
                            selected = subjectFilter == subj,
                            onClick = { onSubjectFilterChange(subj) },
                            label = { Text(if (subj == "ALL") "All Subjects" else subj) }
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.entryId }) { entry ->
            MedAsSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${entry.subjectName} • ${entry.topicTitle.ifBlank { entry.assessmentTitle }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = entry.questionText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "From: ${entry.assessmentTitle} • Scored ${formatMarks(entry.awardedMarks)}/${formatMarks(entry.maxMarks)} (${entry.scorePercent}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = when (entry.masteryStatus) {
                            MistakeMasteryStatus.MASTERED -> MaterialTheme.colorScheme.secondaryContainer
                            MistakeMasteryStatus.IN_REVISION -> MaterialTheme.colorScheme.primaryContainer
                            MistakeMasteryStatus.NEEDS_REVISION -> MaterialTheme.colorScheme.errorContainer
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = entry.masteryStatus.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (entry.missingPoints.isNotEmpty()) {
                    FeedbackBulletSection("Missing Concepts", entry.missingPoints, isError = true)
                }
                if (entry.incorrectStatements.isNotEmpty()) {
                    FeedbackBulletSection("Factual Mistakes", entry.incorrectStatements, isError = true)
                }
                if (entry.contradictions.isNotEmpty()) {
                    FeedbackBulletSection("Contradictions", entry.contradictions, isError = true)
                }
                if (entry.detailedExplanation.isNotBlank()) {
                    Text(
                        text = "Explanation: ${entry.detailedExplanation}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (entry.modelAnswer.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("Model Answer", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(entry.modelAnswer, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (entry.personalRevisionNotes.isNotBlank()) {
                    Text(
                        text = "Personal Revision Notes: ${entry.personalRevisionNotes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Text(
                    text = "Revisions: ${entry.revisionCount} • Retries completed: ${entry.retryAttempts.size}${entry.lastRevisedAtEpochMs?.let { " • Last revised ${AcademicDateUtils.formatDateTime(it)}" } ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (entry.retryAttempts.isNotEmpty()) {
                    val latestRetry = entry.retryAttempts.last()
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Latest Retry (#${entry.retryAttempts.size} • ${latestRetry.selfChecklistPercent}% rubric checklist covered)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = latestRetry.retryAnswerText,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!isParentReadOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { onRetryQuestion(entry) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry Question")
                        }
                        OutlinedButton(onClick = { onEditRevision(entry) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.BookmarkBorder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Update Revision")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerformanceAnalysisTab(
    analysis: PostTestPerformanceAnalysis,
    isParentReadOnly: Boolean,
    onOpenSubmission: (String) -> Unit
) {
    if (analysis.publishedCount == 0) {
        EmptyPostTestState(
            title = "Performance Analytics Pending",
            subtitle = analysis.improvementReportSummary.ifBlank {
                "Published assessment scores, subject trends, and topic-wise weakness analysis will populate automatically after official publication."
            }
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Improvement Report Summary Card
        item {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (isParentReadOnly) "Published Academic Improvement Report" else "Post-Test Performance & Improvement Report",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(text = analysis.improvementReportSummary, style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBadgePill("Overall Avg", "${analysis.overallAveragePercent ?: 0}%", Modifier.weight(1f))
                    StatBadgePill("Published", "${analysis.publishedCount}", Modifier.weight(1f))
                    StatBadgePill(
                        "Trend",
                        analysis.improvementDeltaPercent?.let { if (it >= 0) "+$it%" else "$it%" } ?: "Baseline",
                        Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBadgePill("Missing Pts", "${analysis.totalMissingConcepts}", Modifier.weight(1f))
                    StatBadgePill("Factual Err", "${analysis.totalFactualErrors}", Modifier.weight(1f))
                    StatBadgePill("Mastered", "${analysis.masteredMistakesCount}/${analysis.activeMistakesCount + analysis.masteredMistakesCount}", Modifier.weight(1f))
                }
            }
        }

        // Score Trend Across Published Tests
        item {
            MedAsSurfaceCard {
                Text(
                    text = "Score Trend Across Published Tests",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                analysis.scoreTrend.forEach { pt ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSubmission(pt.submissionId) }
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${pt.dateLabel} • ${pt.subjectName}: ${pt.title}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${formatMarks(pt.awardedMarks)}/${pt.maxMarks} (${pt.scorePercent}%)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (pt.scorePercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }

        // Subject-wise Averages
        if (analysis.subjectAverages.isNotEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "Subject-wise Published Performance",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    analysis.subjectAverages.forEach { subj ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(subj.subjectName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${subj.publishedTestsCount} published test(s) • Latest ${subj.latestPercent}%${subj.trendDeltaPercent?.let { " (${if (it >= 0) "+$it%" else "$it%"})" } ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${subj.averagePercent}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (subj.averagePercent >= 60) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        // Topic-wise Weaknesses
        if (analysis.topicWeaknesses.isNotEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "Topic-wise Weaknesses & Mistake Patterns",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    analysis.topicWeaknesses.forEach { tw ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${tw.subjectName} — ${tw.topicTitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${tw.averagePercent}% avg",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                Text(
                                    text = "Missing concepts: ${tw.missedPointsCount} • Factual errors: ${tw.factualErrorsCount} • Contradictions: ${tw.contradictionsCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Recommendation: ${tw.recommendedAction}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recommended Improvement Actions
        if (analysis.recommendedActions.isNotEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "Recommended Revision Action Plan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    analysis.recommendedActions.forEach { action ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                            Text(action, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrongQuestionRetryDialog(
    entry: MistakeNotebookEntry,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (retryAnswer: String, coveredPoints: List<String>, reflection: String, markMastered: Boolean) -> Unit
) {
    var retryAnswer by remember(entry.entryId) { mutableStateOf("") }
    var reflectionNote by remember(entry.entryId) { mutableStateOf("") }
    var markMastered by remember(entry.entryId) { mutableStateOf(false) }
    val checklistItems = remember(entry.entryId) {
        (entry.missingPoints + entry.incorrectStatements + entry.contradictions).distinct()
    }
    val checkedPoints = remember(entry.entryId) { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Wrong-Question Practice Retry",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = entry.questionText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Safe Practice Mode: Your original submitted test answer and published marks are permanently preserved and will never be overwritten.",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(8.dp)
                    )
                }

                OutlinedTextField(
                    value = retryAnswer,
                    onValueChange = { retryAnswer = it },
                    label = { Text("Write Improved MBBS Answer (min 10 chars)") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                if (checklistItems.isNotEmpty()) {
                    Text(
                        text = "Self-Verify Previously Missed / Incorrect Points Covered:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    checklistItems.forEach { pt ->
                        val isChecked = pt in checkedPoints
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isChecked) checkedPoints.remove(pt) else checkedPoints.add(pt)
                                }
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        if (pt !in checkedPoints) checkedPoints.add(pt)
                                    } else {
                                        checkedPoints.remove(pt)
                                    }
                                }
                            )
                            Text(text = pt, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                OutlinedTextField(
                    value = reflectionNote,
                    onValueChange = { reflectionNote = it },
                    label = { Text("Key Takeaway / Memory Hook (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { markMastered = !markMastered }
                ) {
                    Checkbox(checked = markMastered, onCheckedChange = { markMastered = it })
                    Text("Mark this mistake as Mastered", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(retryAnswer, checkedPoints.toList(), reflectionNote, markMastered) },
                enabled = !isSubmitting && retryAnswer.trim().length >= 10
            ) {
                Text("Save Retry Attempt")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RevisionTrackingDialog(
    entry: MistakeNotebookEntry,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (MistakeMasteryStatus, String) -> Unit
) {
    var selectedStatus by remember(entry.entryId) { mutableStateOf(entry.masteryStatus) }
    var notes by remember(entry.entryId) { mutableStateOf(entry.personalRevisionNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Revision Tracking", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = entry.questionText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MistakeMasteryStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Personal Revision Notes / Mnemonics") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedStatus, notes) },
                enabled = !isSubmitting
            ) {
                Text("Save Revision")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun FeedbackBulletSection(
    title: String,
    items: List<String>,
    isError: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
        )
        items.forEach { item ->
            Text(text = "• $item", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StatBadgePill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyPostTestState(
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        MedAsSurfaceCard {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
