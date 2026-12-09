package com.example.ui.academicadmin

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.FormalExamLifecycle
import com.example.domain.model.FormalExamination
import com.example.domain.model.RubricCriterion
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.domain.model.TheoryQuestionType
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.formatMarks
import java.util.UUID

@Composable
fun AcademicAdminDashboardScreen(
    viewModel: AcademicAdminViewModel,
    onNavigateBack: () -> Unit,
    onOpenDailySchedule: () -> Unit,
    onOpenEvaluationReview: (String) -> Unit,
    onOpenParentManagement: () -> Unit = {},
    onOpenAiNotesStudio: () -> Unit = {},
    onOpenVisualLearningStudioAdmin: () -> Unit = {},
    onOpenMedSignCollegeAdmin: () -> Unit = {},
    isStandaloneAdminSession: Boolean = false,
    onSwitchToStudentView: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var submissionFilter by remember { mutableStateOf("ALL") }
    var showCreateExamDialog by remember { mutableStateOf(false) }
    var lifecycleDialogTarget by remember { mutableStateOf<Pair<FormalExamination, FormalExamLifecycle>?>(null) }
    var retakeDialogTarget by remember { mutableStateOf<FormalExamination?>(null) }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = if (isStandaloneAdminSession) "MED SIGN Admin Portal" else "Academic Admin Console",
                subtitle = if (state.adminAccess.isAdmin) {
                    "${state.adminAccess.role?.name ?: "ADMIN"} • Verified Admin Session"
                } else {
                    "Restricted Administrator Portal"
                },
                onNavigateBack = if (isStandaloneAdminSession) null else onNavigateBack,
                actions = {
                    if (state.adminAccess.isAdmin) {
                        IconButton(onClick = { viewModel.syncNow() }) {
                            Icon(Icons.Filled.Sync, contentDescription = "Sync All Records")
                        }
                    }
                    if (onSignOut != null) {
                        IconButton(onClick = onSignOut) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (!state.adminAccess.isAdmin) {
            // Strict RBAC lock view
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MedAsSurfaceCard {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Administrator Access Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "MED SIGN Admin Login is strictly restricted to verified Administrator accounts (enforced in Firestore Security Rules). Students and Parents must sign in through their dedicated role tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Current account: ${state.adminAccess.email ?: "Not signed in"} (${state.adminAccess.statusNote})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isStandaloneAdminSession && onSignOut != null) {
                        Button(
                            onClick = onSignOut,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out & Choose Correct Role")
                        }
                    } else {
                        Button(onClick = onNavigateBack) { Text("Return to Student View") }
                    }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Evaluations (${state.provisionalAwaitingApprovalCount + state.pendingEvaluationCount})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Formal Exams (${state.allFormalExams.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Audit Log (${state.auditLogs.size})") })
            }

            if (state.isBusy) {
                MedAsSurfaceCard(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(state.busyLabel.ifBlank { "Working..." }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // TAB 0: Executive Academic Monitoring Overview
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            MedAsSurfaceCard(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Academic Oversight Dashboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Real-time oversight of MBBS schedules, theory assessments, provisional AI evaluations, and published marks.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onOpenDailySchedule, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Manage Schedule")
                                    }
                                    OutlinedButton(onClick = { showCreateExamDialog = true }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("New Formal Exam")
                                    }
                                }
                                OutlinedButton(
                                    onClick = onOpenParentManagement,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Parent / Guardian Invitations, Approvals & Messages")
                                }
                                Button(
                                    onClick = onOpenAiNotesStudio,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("AI Notes Studio • Exam Notes & Instant Flashcards")
                                }
                                Button(
                                    onClick = onOpenVisualLearningStudioAdmin,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Visual Learning Studio • Diagrams & Approval")
                                }
                                OutlinedButton(
                                    onClick = onOpenMedSignCollegeAdmin,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.School, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("College & Faculty Exam Administration")
                                }
                                if (isStandaloneAdminSession && onSwitchToStudentView != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = state.adminAccess.email ?: "Verified Admin",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(onClick = onSwitchToStudentView) {
                                            Text("Preview Student View")
                                        }
                                    }
                                }
                            }
                        }

                        // Live Connected Students & Parent Linking Card
                        item {
                            MedAsSurfaceCard(
                                containerColor = if (state.pendingParentLinkRequestsCount > 0) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                borderColor = if (state.pendingParentLinkRequestsCount > 0) {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Group,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = "Connected Students & Parent Linking",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Auto-synced live when students sign in on any device",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = MaterialTheme.shapes.extraSmall
                                    ) {
                                        Text(
                                            text = "${state.registeredStudents.size} Student(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    AdminKpiTile(
                                        title = "Pending Parent Requests",
                                        value = "${state.pendingParentLinkRequestsCount}",
                                        subtitle = if (state.pendingParentLinkRequestsCount > 0) "Needs approval" else "All clear",
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminKpiTile(
                                        title = "Active Guardian Links",
                                        value = "${state.activeGuardianLinksCount}",
                                        subtitle = "Read-only live sync",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (state.registeredStudents.isEmpty()) {
                                    Text(
                                        text = "No students have signed in yet. As soon as a student signs in on their MED SIGN phone, their profile appears here automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    state.registeredStudents.take(6).forEach { student ->
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Person,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = student.fullName.ifBlank { "MBBS Student" },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            append(student.studentCode.ifBlank { student.studentUid.take(8) })
                                                            if (student.academicYearLabel.isNotBlank()) append(" • ${student.academicYearLabel}")
                                                            if (student.email.isNotBlank()) append(" • ${student.email}")
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = MaterialTheme.shapes.extraSmall
                                            ) {
                                                Text(
                                                    text = "Live",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (state.registeredStudents.size > 6) {
                                        Text(
                                            text = "+ ${state.registeredStudents.size - 6} more student(s) in Parent Governance",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Button(
                                    onClick = onOpenParentManagement,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (state.pendingParentLinkRequestsCount > 0) {
                                            "Review ${state.pendingParentLinkRequestsCount} Pending Parent Request(s) & Invite Codes"
                                        } else {
                                            "Generate Parent Invite Code & Manage Links"
                                        }
                                    )
                                }
                            }
                        }

                        // KPI Grid
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                AdminKpiTile("Today Schedule", "${state.todayCompletionPercent}%", "${state.completedTopicsCount} done total", Modifier.weight(1f))
                                AdminKpiTile("Overdue Topics", "${state.overdueTopicsCount}", "${state.pendingTopicsCount} pending", Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                AdminKpiTile("Awaiting Review", "${state.provisionalAwaitingApprovalCount + state.pendingEvaluationCount}", "${state.provisionalAwaitingApprovalCount} AI provisional", Modifier.weight(1f))
                                AdminKpiTile("Published Results", "${state.publishedResultsCount}", "${state.dailyTestAttemptsCount} daily • ${state.formalExamAttemptsCount} formal", Modifier.weight(1f))
                            }
                        }
                        if (state.missedFormalExamsCount > 0) {
                            item {
                                MedAsSurfaceCard(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)) {
                                    Text(
                                        text = "${state.missedFormalExamsCount} Formal Examination(s) closed without submission (Missed).",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        // Subject-wise Performance
                        item {
                            MedAsSurfaceCard {
                                Text("Subject-Wise Published Performance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (state.subjectPerformance.isEmpty()) {
                                    Text("Publish at least one evaluation to view subject averages.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    state.subjectPerformance.forEach { row ->
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("${row.subjectName} (${row.publishedCount} graded)", style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                "${row.averagePercent}%",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (row.averagePercent >= 50) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Topic Weaknesses
                        if (state.weakTopics.isNotEmpty()) {
                            item {
                                MedAsSurfaceCard {
                                    Text("Identified Topic Weaknesses (From AI Rubric Gaps)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    state.weakTopics.forEach { w ->
                                        Text("• $w", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // TAB 1: All Submitted Answer Sheets & Evaluation Queue
                    val filteredSubs = when (submissionFilter) {
                        "PENDING_REVIEW" -> state.allSubmissions.filter {
                            it.status in listOf(
                                SubmissionWorkflowStatus.SUBMITTED,
                                SubmissionWorkflowStatus.UNDER_EVALUATION,
                                SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL,
                                SubmissionWorkflowStatus.REJECTED_FOR_REVALUATION,
                                SubmissionWorkflowStatus.EVALUATED_APPROVED
                            )
                        }
                        "DAILY" -> state.allSubmissions.filter { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST }
                        "FORMAL" -> state.allSubmissions.filter { it.assessmentKind == AssessmentKind.FORMAL_EXAM }
                        "PUBLISHED" -> state.allSubmissions.filter { it.isPublishedToStudent }
                        else -> state.allSubmissions
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "ALL" to "All (${state.allSubmissions.size})",
                                    "PENDING_REVIEW" to "Needs Review",
                                    "DAILY" to "Daily Tests",
                                    "FORMAL" to "Formal Exams",
                                    "PUBLISHED" to "Published"
                                ).forEach { (key, label) ->
                                    FilterChip(
                                        selected = submissionFilter == key,
                                        onClick = { submissionFilter = key },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }

                        if (filteredSubs.isEmpty()) {
                            item {
                                MedAsSurfaceCard {
                                    Text("No submissions match this filter.", style = MaterialTheme.typography.bodyMedium)
                                    OutlinedButton(
                                        onClick = { viewModel.syncNow() },
                                        enabled = !state.isBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Sync Student Submissions Now")
                                    }
                                }
                            }
                        } else {
                            items(filteredSubs, key = { it.id }) { sub ->
                                MedAsSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${sub.assessmentKind.label} • ${sub.subjectName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Surface(
                                            color = if (sub.isPublishedToStudent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            shape = MaterialTheme.shapes.extraSmall
                                        ) {
                                            Text(
                                                text = sub.status.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(sub.assessmentTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Student: ${sub.studentName} • Attempt #${sub.attemptNumber} • Receipt: ${sub.receiptCode.ifBlank { "In Progress" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "AI Provisional: ${sub.aiProvisionalMarks?.let { "${formatMarks(it)}/${sub.maxMarks}" } ?: "Pending"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Final Approved: ${sub.finalApprovedMarks?.let { "${formatMarks(it)}/${sub.maxMarks}" } ?: "Not Approved"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sub.isPublishedToStudent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Button(
                                        onClick = { onOpenEvaluationReview(sub.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (sub.isPublishedToStudent) "Inspect / Revise Published Marks" else "Review AI Evaluation & Publish")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // TAB 2: Formal Examination Management
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Button(
                                onClick = { showCreateExamDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Create New Formal Examination")
                            }
                        }

                        if (state.allFormalExams.isEmpty()) {
                            item {
                                MedAsSurfaceCard {
                                    Text("No Formal Examinations Created", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Create an official examination with date, start/end window, duration, max & passing marks, and manual or AI-generated rubric questions.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(state.allFormalExams, key = { it.id }) { exam ->
                                val attemptCount = state.allSubmissions.count { it.assessmentId == exam.id }
                                MedAsSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(exam.subjectName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                        Surface(
                                            color = when (exam.lifecycle) {
                                                FormalExamLifecycle.PUBLISHED, FormalExamLifecycle.SCHEDULED, FormalExamLifecycle.REOPENED -> MaterialTheme.colorScheme.secondaryContainer
                                                FormalExamLifecycle.CANCELLED -> MaterialTheme.colorScheme.errorContainer
                                                FormalExamLifecycle.DRAFT -> MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            shape = MaterialTheme.shapes.extraSmall
                                        ) {
                                            Text(
                                                exam.lifecycle.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(exam.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${AcademicDateUtils.formatEpochDay(exam.examDateEpochDay)} • ${AcademicDateUtils.formatTime(exam.windowStartEpochMs)} – ${AcademicDateUtils.formatTime(exam.windowEndEpochMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "${exam.questions.size} Questions • Max ${exam.maxMarks} (Pass ${exam.passingMarks}) • ${exam.durationMinutes} min • $attemptCount attempt(s)",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    if (exam.statusReason.isNotBlank()) {
                                        Text("Reason: ${exam.statusReason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (exam.lifecycle == FormalExamLifecycle.DRAFT) {
                                            Button(onClick = {
                                                viewModel.updateFormalExamLifecycle(exam.id, FormalExamLifecycle.PUBLISHED, "Published for students by Administrator")
                                            }) {
                                                Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Publish")
                                            }
                                        }
                                        if (exam.lifecycle != FormalExamLifecycle.REOPENED && exam.lifecycle != FormalExamLifecycle.DRAFT) {
                                            OutlinedButton(onClick = { lifecycleDialogTarget = exam to FormalExamLifecycle.REOPENED }) {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Reopen")
                                            }
                                        }
                                        if (exam.lifecycle != FormalExamLifecycle.CANCELLED) {
                                            OutlinedButton(onClick = { lifecycleDialogTarget = exam to FormalExamLifecycle.CANCELLED }) {
                                                Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Cancel")
                                            }
                                        }
                                        OutlinedButton(onClick = { retakeDialogTarget = exam }) {
                                            Text("Authorize Retake")
                                        }
                                        IconButton(onClick = { viewModel.deleteFormalExam(exam.id, "Removed by Administrator") }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // TAB 3: Immutable Academic Audit Trail
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.auditLogs.isEmpty()) {
                            item {
                                MedAsSurfaceCard {
                                    Text("No audit entries recorded yet.", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        } else {
                            items(state.auditLogs, key = { it.id }) { log ->
                                MedAsSurfaceCard(contentPadding = 12.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${log.entityType} • ${log.action}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = AcademicDateUtils.formatDateTime(log.timestampEpochMs, "dd MMM, hh:mm a"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (log.previousValue.isNotBlank() || log.newValue.isNotBlank()) {
                                        Text(
                                            text = "${log.previousValue.ifBlank { "—" }} → ${log.newValue}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Text(
                                        text = "By ${log.actorRole} • Reason: ${log.reason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateExamDialog) {
        CreateFormalExamDialog(
            onDismiss = { showCreateExamDialog = false },
            onCreate = { title, subject, focus, dayOffset, startH, endH, duration, maxM, passM, qCount, types, instructions, manualQs, useAi, publishNow ->
                viewModel.saveFormalExamWithAiOrManual(
                    existingId = null,
                    title = title,
                    subjectName = subject,
                    topicFocus = focus,
                    dayOffsetFromToday = dayOffset,
                    startHour = startH,
                    endHour = endH,
                    durationMinutes = duration,
                    maxMarks = maxM,
                    passingMarks = passM,
                    questionCount = qCount,
                    allowedTypes = types,
                    instructions = instructions,
                    manualQuestions = manualQs,
                    generateWithAi = useAi,
                    publishImmediately = publishNow
                )
                showCreateExamDialog = false
            }
        )
    }

    lifecycleDialogTarget?.let { (exam, targetLifecycle) ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { lifecycleDialogTarget = null },
            title = { Text("${targetLifecycle.label} Examination") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(exam.title, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Recorded Official Reason (Required)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateFormalExamLifecycle(exam.id, targetLifecycle, reason)
                        lifecycleDialogTarget = null
                    },
                    enabled = reason.trim().isNotBlank()
                ) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { lifecycleDialogTarget = null }) { Text("Cancel") } }
        )
    }

    retakeDialogTarget?.let { exam ->
        val defaultStudentUid = state.allSubmissions.firstOrNull { it.assessmentId == exam.id }?.studentUid
            ?: state.registeredStudents.firstOrNull()?.studentUid
            ?: "local_student"
        var studentUid by remember { mutableStateOf(defaultStudentUid) }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { retakeDialogTarget = null },
            title = { Text("Authorize Retake Attempt") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Exam: ${exam.title}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    if (state.registeredStudents.isNotEmpty()) {
                        Text(
                            text = "Select Connected Student",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.registeredStudents.forEach { student ->
                                FilterChip(
                                    selected = studentUid == student.studentUid,
                                    onClick = { studentUid = student.studentUid },
                                    label = {
                                        Text("${student.fullName.ifBlank { "Student" }} (${student.studentCode.ifBlank { student.studentUid.take(6) }})")
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = studentUid,
                        onValueChange = { studentUid = it },
                        label = { Text("Student UID") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Official Retake Reason (Required)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.authorizeRetake(exam.id, studentUid.trim(), reason)
                        retakeDialogTarget = null
                    },
                    enabled = studentUid.isNotBlank() && reason.trim().isNotBlank()
                ) { Text("Authorize") }
            },
            dismissButton = { TextButton(onClick = { retakeDialogTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminKpiTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    MedAsSurfaceCard(modifier = modifier, contentPadding = 12.dp) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun CreateFormalExamDialog(
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        subject: String,
        focus: String,
        dayOffset: Long,
        startHour: Int,
        endHour: Int,
        duration: Int,
        maxMarks: Int,
        passMarks: Int,
        qCount: Int,
        types: List<TheoryQuestionType>,
        instructions: String,
        manualQuestions: List<AssessmentQuestion>,
        useAi: Boolean,
        publishNow: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf("MBBS Internal Assessment Theory Paper") }
    var subject by remember { mutableStateOf("PSM (Community Medicine)") }
    var focus by remember { mutableStateOf("Epidemiology, Communicable Diseases & National Health Programmes") }
    var dayOffset by remember { mutableStateOf("0") }
    var startHour by remember { mutableStateOf("0") }
    var endHour by remember { mutableStateOf("23") }
    var duration by remember { mutableStateOf("90") }
    var maxMarks by remember { mutableStateOf("50") }
    var passMarks by remember { mutableStateOf("25") }
    var qCount by remember { mutableStateOf("5") }
    var instructions by remember { mutableStateOf("") }
    var useAi by remember { mutableStateOf(true) }
    var publishNow by remember { mutableStateOf(true) }
    var manualStem by remember { mutableStateOf("") }
    var manualMarks by remember { mutableStateOf("10") }
    val manualList = remember { mutableStateListOf<AssessmentQuestion>() }
    var selectedTypes by remember {
        mutableStateOf(
            setOf(
                TheoryQuestionType.LONG_ANSWER,
                TheoryQuestionType.SHORT_ANSWER,
                TheoryQuestionType.CLINICAL_CASE
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Formal Examination") },
        text = {
            LazyColumn(
                modifier = Modifier.height(440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Exam Title *") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("PSM (Community Medicine)", "FMT (Forensic Medicine)", "Ophthalmology", "ENT").forEach { s ->
                            FilterChip(selected = subject == s, onClick = { subject = s }, label = { Text(s.substringBefore(" ")) })
                        }
                    }
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject *") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = dayOffset,
                            onValueChange = { dayOffset = it },
                            label = { Text("Day Offset (0=Today)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = startHour,
                            onValueChange = { startHour = it },
                            label = { Text("Start Hr") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.7f)
                        )
                        OutlinedTextField(
                            value = endHour,
                            onValueChange = { endHour = it },
                            label = { Text("End Hr") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("Min") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = maxMarks, onValueChange = { maxMarks = it }, label = { Text("Max Marks") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = passMarks, onValueChange = { passMarks = it }, label = { Text("Pass") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Generate Questions with AI", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Switch(checked = useAi, onCheckedChange = { useAi = it })
                    }
                }
                if (useAi) {
                    item {
                        OutlinedTextField(value = focus, onValueChange = { focus = it }, label = { Text("Syllabus / Topic Focus") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = qCount, onValueChange = { qCount = it }, label = { Text("Question Count") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TheoryQuestionType.entries.forEach { t ->
                                val active = t in selectedTypes
                                FilterChip(
                                    selected = active,
                                    onClick = { selectedTypes = if (active && selectedTypes.size > 1) selectedTypes - t else selectedTypes + t },
                                    label = { Text(t.label.substringBefore(" (")) }
                                )
                            }
                        }
                    }
                } else {
                    item {
                        OutlinedTextField(value = manualStem, onValueChange = { manualStem = it }, label = { Text("Manual Question Text") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = manualMarks, onValueChange = { manualMarks = it }, label = { Text("Marks") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            Button(
                                onClick = {
                                    val m = manualMarks.toIntOrNull()?.coerceIn(1, 50) ?: 10
                                    if (manualStem.isNotBlank()) {
                                        manualList.add(
                                            AssessmentQuestion(
                                                id = "mq_${UUID.randomUUID().toString().take(8)}",
                                                orderIndex = manualList.size,
                                                questionText = manualStem.trim(),
                                                questionType = if (m >= 10) TheoryQuestionType.LONG_ANSWER.name else TheoryQuestionType.SHORT_ANSWER.name,
                                                subjectName = subject,
                                                maxMarks = m,
                                                rubric = listOf(
                                                    RubricCriterion("r1", "Core Medical Accuracy & Explanation", m.toDouble(), emptyList())
                                                )
                                            )
                                        )
                                        manualStem = ""
                                    }
                                }
                            ) { Text("Add Q") }
                        }
                        Text("Manual questions added: ${manualList.size}", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Instructions (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Publish Immediately (OFF = Save Draft)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = publishNow, onCheckedChange = { publishNow = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mMarks = maxMarks.toIntOrNull()?.coerceIn(5, 500) ?: 50
                    val pMarks = passMarks.toIntOrNull()?.coerceIn(0, mMarks) ?: (mMarks / 2)
                    onCreate(
                        title,
                        subject,
                        focus,
                        dayOffset.toLongOrNull() ?: 0L,
                        startHour.toIntOrNull()?.coerceIn(0, 22) ?: 0,
                        endHour.toIntOrNull()?.coerceIn(1, 23) ?: 23,
                        duration.toIntOrNull()?.coerceIn(10, 360) ?: 90,
                        mMarks,
                        pMarks,
                        qCount.toIntOrNull()?.coerceIn(1, 25) ?: 5,
                        selectedTypes.toList(),
                        instructions,
                        manualList.toList(),
                        useAi,
                        publishNow
                    )
                },
                enabled = title.isNotBlank() && subject.isNotBlank() && (useAi || manualList.isNotEmpty() || !publishNow)
            ) { Text(if (publishNow) "Create & Publish" else "Save Draft") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
