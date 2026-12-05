package com.example.ui.formalexam

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.FormalExamDisplayStatus
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.StudentEvaluationResultSection
import com.example.ui.components.formatMarks
import com.example.ui.dailytest.resolveFileMeta
import kotlinx.coroutines.delay

@Composable
fun FormalExamCentreScreen(
    viewModel: FormalExamCentreViewModel,
    onNavigateBack: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onOpenAdminReview: (String) -> Unit,
    onOpenPostTestReview: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSubmitConfirm by remember { mutableStateOf(false) }
    var activeUploadQuestionId by remember { mutableStateOf<String?>(null) }

    val activeExam = state.activeExam
    val activeSub = state.activeSubmission

    val draftAnswers = remember(activeSub?.id) {
        mutableStateMapOf<String, String>().apply {
            activeSub?.answers?.forEach { put(it.questionId, it.typedAnswer) }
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

    // Countdown timer when formal examination is IN_PROGRESS
    var remainingSeconds by remember(activeSub?.id, activeExam?.durationMinutes) {
        val durSec = (activeExam?.durationMinutes ?: 180) * 60L
        val elapsedSec = if (activeSub != null) ((System.currentTimeMillis() - activeSub.startedAtEpochMs) / 1000L).coerceAtLeast(0L) else 0L
        mutableLongStateOf((durSec - elapsedSec).coerceAtLeast(0L))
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
                title = "Formal Examination Centre",
                subtitle = "Official MBBS Examinations & Timetable",
                onNavigateBack = {
                    if (selectedTab == 1 && activeExam != null && activeSub?.status != SubmissionWorkflowStatus.IN_PROGRESS) {
                        viewModel.selectExam(null)
                        selectedTab = 0
                    } else {
                        onNavigateBack()
                    }
                },
                actions = {
                    if (state.adminAccess.isAdmin) {
                        IconButton(onClick = onOpenAdminConsole) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Manage Examinations")
                        }
                    }
                    IconButton(onClick = { viewModel.syncNow() }) {
                        Icon(Icons.Filled.Sync, contentDescription = "Sync Examinations")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Timetable (${state.exams.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Exam Hall") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Results (${state.allFormalSubmissions.count { it.isPublishedToStudent }})") }
                )
            }

            if (state.isBusy) {
                MedAsSurfaceCard(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(state.busyLabel.ifBlank { "Processing..." }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // TAB 1: Official Examination Timetable
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            MedAsSurfaceCard(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Filled.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Office of the Controller of Examinations",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Formal examinations are separate from Daily Theory Tests. Attempts are strictly permitted only during authorized windows.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (state.exams.isEmpty()) {
                            item {
                                MedAsSurfaceCard {
                                    Text("No Formal Examinations Scheduled", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (state.adminAccess.isAdmin) {
                                            "Open the Administrator Console to schedule and publish official MBBS examinations."
                                        } else {
                                            "Official scheduled examinations will appear here once published by the Administrator."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (state.adminAccess.isAdmin) {
                                        Button(onClick = onOpenAdminConsole) {
                                            Text("Schedule Formal Exam (Admin)")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(state.exams, key = { it.exam.id }) { item ->
                                FormalExamTimetableCard(
                                    item = item,
                                    onOpenDetails = {
                                        viewModel.selectExam(item.exam.id)
                                        selectedTab = 1
                                    }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    // TAB 2: Official Exam Hall (Instructions / Active Exam / Submission Receipt / Result)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (activeExam == null) {
                            item {
                                MedAsSurfaceCard {
                                    Text("Select an Examination from the Timetable", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Choose any scheduled or active examination from the Timetable tab to view official instructions, enter the examination hall, or view your receipt.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(onClick = { selectedTab = 0 }) { Text("View Examination Timetable") }
                                }
                            }
                        } else if (activeSub == null || (activeSub.status != SubmissionWorkflowStatus.IN_PROGRESS && state.exams.firstOrNull { it.exam.id == activeExam.id }?.retakeAuthorized == true)) {
                            // Pre-start Examination Instructions & Authorized Window Gate
                            val entry = state.exams.firstOrNull { it.exam.id == activeExam.id }
                            val status = entry?.displayStatus ?: FormalExamDisplayStatus.UPCOMING
                            item {
                                MedAsSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(activeExam.subjectName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                        ExamStatusChip(status)
                                    }
                                    Text(activeExam.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "Date: ${AcademicDateUtils.formatEpochDay(activeExam.examDateEpochDay)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Window: ${AcademicDateUtils.formatDateTime(activeExam.windowStartEpochMs)} to ${AcademicDateUtils.formatDateTime(activeExam.windowEndEpochMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Max Marks: ${activeExam.maxMarks}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        Text("Passing: ${activeExam.passingMarks}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        Text("Duration: ${activeExam.durationMinutes} min", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (activeExam.statusReason.isNotBlank()) {
                                        Text(
                                            text = "Official Notice: ${activeExam.statusReason}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text("Official Examination Instructions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(activeExam.instructions, style = MaterialTheme.typography.bodySmall)
                                    Spacer(Modifier.height(4.dp))
                                    val canEnter = status == FormalExamDisplayStatus.AVAILABLE || entry?.retakeAuthorized == true
                                    Button(
                                        onClick = { viewModel.startOrResumeExam(activeExam.id) },
                                        enabled = canEnter && !state.isBusy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            when {
                                                entry?.retakeAuthorized == true -> "Start Authorized Retake Examination"
                                                canEnter -> "Enter Examination Hall & Start Timer"
                                                status == FormalExamDisplayStatus.UPCOMING -> "Examination Not Yet Open"
                                                status == FormalExamDisplayStatus.CANCELLED -> "Examination Cancelled"
                                                else -> "Examination Window Closed"
                                            }
                                        )
                                    }
                                }
                            }
                            if (activeSub != null) {
                                item {
                                    StudentEvaluationResultSection(
                                        submission = activeSub,
                                        questions = activeExam.questions,
                                        passingMarks = activeExam.passingMarks,
                                        onOpenFullPostTestReview = onOpenPostTestReview
                                    )
                                }
                            }
                        } else if (activeSub.status == SubmissionWorkflowStatus.IN_PROGRESS) {
                            // Active Formal Examination Script Writer + Timer + Uploads
                            item {
                                MedAsSurfaceCard(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(activeExam.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${activeExam.subjectName} • Attempt #${activeSub.attemptNumber} • Max ${activeExam.maxMarks} Marks",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            color = if (remainingSeconds < 600) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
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
                                                    tint = if (remainingSeconds < 600) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                                                )
                                                val h = remainingSeconds / 3600
                                                val m = (remainingSeconds % 3600) / 60
                                                val s = remainingSeconds % 60
                                                val formatted = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
                                                Text(
                                                    text = formatted,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (remainingSeconds < 600) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Answer Booklet Upload Card
                            item {
                                MedAsSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Handwritten Answer Booklet (Images / PDF)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Upload pages in strict serial order. Page order is preserved for AI & Administrator review.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        OutlinedButton(onClick = {
                                            activeUploadQuestionId = null
                                            filePicker.launch(arrayOf("image/*", "application/pdf"))
                                        }) {
                                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Upload")
                                        }
                                    }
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

                            // Formal Examination Questions
                            itemsIndexed(activeExam.questions, key = { _, q -> q.id }) { idx, q ->
                                val qAnswer = activeSub.answers.firstOrNull { it.questionId == q.id }
                                val currentText = draftAnswers[q.id] ?: qAnswer?.typedAnswer.orEmpty()
                                MedAsSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Question ${idx + 1} • ${q.resolvedType.label}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text("${q.maxMarks} Marks", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Text(q.questionText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    OutlinedTextField(
                                        value = currentText,
                                        onValueChange = { updated ->
                                            draftAnswers[q.id] = updated
                                            viewModel.autoSaveAnswer(q.id, updated)
                                        },
                                        label = { Text("Typed Examination Answer (Auto-saved)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 5
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${qAnswer?.attachedPages?.size ?: 0} page(s) attached",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(onClick = {
                                            activeUploadQuestionId = q.id
                                            filePicker.launch(arrayOf("image/*", "application/pdf"))
                                        }) {
                                            Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Attach Sheet")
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
                                    Text("Submit Formal Examination Script")
                                }
                            }
                        } else {
                            // Submitted / Under Evaluation / Published Official Result
                            item {
                                StudentEvaluationResultSection(
                                    submission = activeSub,
                                    questions = activeExam.questions,
                                    passingMarks = activeExam.passingMarks,
                                    onOpenFullPostTestReview = onOpenPostTestReview
                                )
                            }
                            if (state.adminAccess.isAdmin) {
                                item {
                                    OutlinedButton(
                                        onClick = { onOpenAdminReview(activeSub.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Review & Publish in Admin Evaluation Console")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // TAB 3: My Formal Examination Results & Receipts
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (state.allFormalSubmissions.isEmpty()) {
                            item {
                                MedAsSurfaceCard {
                                    Text("No Formal Examination Submissions Yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Completed examinations, submission receipts, and official published results will appear here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(state.allFormalSubmissions, key = { it.id }) { sub ->
                                MedAsSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sub.assessmentTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${sub.subjectName} • Attempt #${sub.attemptNumber} • Receipt: ${sub.receiptCode.ifBlank { "In Progress" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (sub.isPublishedToStudent) {
                                            Text(
                                                text = "${formatMarks(sub.finalApprovedMarks ?: 0.0)} / ${sub.maxMarks}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        } else {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = MaterialTheme.shapes.extraSmall
                                            ) {
                                                Text(
                                                    text = sub.status.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = {
                                            viewModel.selectExam(sub.assessmentId)
                                            selectedTab = 1
                                        }) {
                                            Text(if (sub.isPublishedToStudent) "View Official Result Sheet" else "View Receipt / Status")
                                        }
                                        if (state.adminAccess.isAdmin) {
                                            TextButton(onClick = { onOpenAdminReview(sub.id) }) {
                                                Text("Admin Review")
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
    }

    if (showSubmitConfirm) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            title = { Text("Submit Formal Examination?") },
            text = {
                Text(
                    "Once submitted, your script is permanently locked and cannot be edited or re-attempted unless the Administrator authorizes a retake. An official receipt will be generated immediately."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSubmitConfirm = false
                    viewModel.submitFormalExam()
                }) { Text("Final Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FormalExamTimetableCard(
    item: FormalExamEntryItem,
    onOpenDetails: () -> Unit
) {
    val exam = item.exam
    MedAsSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = exam.subjectName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            ExamStatusChip(item.displayStatus)
        }
        Text(text = exam.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            text = "${AcademicDateUtils.formatEpochDay(exam.examDateEpochDay)} • ${AcademicDateUtils.formatTime(exam.windowStartEpochMs)} – ${AcademicDateUtils.formatTime(exam.windowEndEpochMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Duration: ${exam.durationMinutes} min", style = MaterialTheme.typography.labelSmall)
            Text("Max Marks: ${exam.maxMarks}", style = MaterialTheme.typography.labelSmall)
            Text("Pass Marks: ${exam.passingMarks}", style = MaterialTheme.typography.labelSmall)
        }
        if (item.retakeAuthorized) {
            Text(
                text = "Administrator has authorized a retake attempt for you.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (item.latestSubmission?.isPublishedToStudent == true) {
            Text(
                text = "Official Result: ${formatMarks(item.latestSubmission.finalApprovedMarks ?: 0.0)} / ${exam.maxMarks}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
        }
        Button(
            onClick = onOpenDetails,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when (item.displayStatus) {
                    FormalExamDisplayStatus.AVAILABLE -> "Enter Examination Hall"
                    FormalExamDisplayStatus.IN_PROGRESS -> "Resume Examination"
                    FormalExamDisplayStatus.PUBLISHED -> "View Published Result Sheet"
                    else -> "View Instructions & Status"
                }
            )
        }
    }
}

@Composable
fun ExamStatusChip(status: FormalExamDisplayStatus) {
    val (bg, fg) = when (status) {
        FormalExamDisplayStatus.AVAILABLE, FormalExamDisplayStatus.PUBLISHED ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        FormalExamDisplayStatus.IN_PROGRESS, FormalExamDisplayStatus.UPCOMING ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        FormalExamDisplayStatus.CANCELLED, FormalExamDisplayStatus.MISSED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = MaterialTheme.shapes.extraSmall) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
