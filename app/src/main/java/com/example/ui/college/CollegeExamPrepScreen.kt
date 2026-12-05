package com.example.ui.college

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.admin.formatEpochDay
import com.example.ui.components.AnswerReadinessPill
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmStarRatingPill

private enum class CollegePrepTab(val label: String) {
    SYLLABUS_QUESTIONS("Syllabus & TM Qs"),
    PLANNER("Study Planner"),
    CIRCULARS_DATES("Dates & Circulars")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CollegeExamPrepScreen(
    viewModel: CollegeExamPrepViewModel,
    onNavigateBack: () -> Unit,
    onOpenQuestion: (String) -> Unit,
    onWriteHandwrittenAnswer: (questionId: String, examId: String?, collegeId: String?) -> Unit,
    onOpenMyWrittenAnswers: (collegeId: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(CollegePrepTab.SYLLABUS_QUESTIONS) }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MedAsTopAppBar(
                title = "College Exam Prep",
                subtitle = state.selectedCollege?.shortCode,
                onNavigateBack = onNavigateBack,
                backTestTag = "college_prep_back_button",
                actions = {
                    OutlinedButton(
                        onClick = { onOpenMyWrittenAnswers(state.selectedCollege?.id) },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("college_open_written_answers_button")
                    ) {
                        Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("My Written Answers")
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (state.isLoading) {
                LoadingStateView(label = "Loading college examinations...", modifier = Modifier.align(Alignment.Center))
            } else if (state.colleges.isEmpty()) {
                EmptyStateView(
                    title = "No Colleges Available Yet",
                    message = "Your college administrator has not assigned your account or opened a college catalog yet. Share your UID from Settings with your MED SIGN Admin.",
                    modifier = Modifier.widthIn(max = 640.dp).padding(20.dp)
                )
            } else {
                val college = state.selectedCollege
                LazyColumn(
                    modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // College Tenant Switcher
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Your Assigned / Open Colleges", style = MaterialTheme.typography.titleMedium)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    state.colleges.forEach { col ->
                                        FilterChip(
                                            selected = college?.id == col.id,
                                            onClick = { viewModel.selectCollege(col.id) },
                                            label = { Text("${col.shortCode} • ${col.name.take(22)}") }
                                        )
                                    }
                                }
                                if (college != null && !state.isEnrolledInSelected) {
                                    Button(
                                        onClick = viewModel::enrollInSelectedOpenCollege,
                                        enabled = !state.isBusy,
                                        modifier = Modifier.testTag("college_self_enroll_button")
                                    ) {
                                        Text("Join ${college.shortCode} Examination Workspace")
                                    }
                                }
                            }
                        }
                    }

                    if (college != null && state.isEnrolledInSelected) {
                        // Examination Selector + View Tabs
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Published Examinations (${state.examinations.size})", style = MaterialTheme.typography.titleMedium)
                                if (state.examinations.isEmpty()) {
                                    EmptyStateView(
                                        title = "No Published Examinations",
                                        message = "Your college admin hasn't published an examination syllabus for ${college.shortCode} yet.",
                                        showIllustration = false
                                    )
                                } else {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        state.examinations.forEach { exam ->
                                            FilterChip(
                                                selected = state.selectedExam?.id == exam.id,
                                                onClick = { viewModel.selectExam(exam.id) },
                                                label = { Text("${exam.examType.label}: ${exam.title}") }
                                            )
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CollegePrepTab.entries.forEach { tab ->
                                            FilterChip(
                                                selected = activeTab == tab,
                                                onClick = { activeTab = tab },
                                                label = { Text(tab.label) },
                                                modifier = Modifier.testTag("college_tab_${tab.name}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.selectedExam != null) {
                            when (activeTab) {
                                CollegePrepTab.SYLLABUS_QUESTIONS -> {
                                    if (state.syllabusNodes.isEmpty()) {
                                        item {
                                            EmptyStateView(
                                                title = "Official Syllabus Topics Pending",
                                                message = "Topics extracted and verified by your college admin will appear here.",
                                                showIllustration = false
                                            )
                                        }
                                    } else {
                                        items(state.syllabusNodes, key = { it.id }) { node ->
                                            val completed = node.id in state.completedNodeIds
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = MaterialTheme.shapes.medium,
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Checkbox(checked = completed, onCheckedChange = { viewModel.toggleNodeCompleted(node) })
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text("${node.subjectName} • ${node.chapterTitle}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                                            Text(node.topicTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                                            if (node.subtopicTitle.isNotBlank()) {
                                                                Text("Subtopic: ${node.subtopicTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                            }
                                                        }
                                                    }
                                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        StatusBadge(node.difficulty.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                                        if (node.verified) {
                                                            StatusBadge("Admin Verified", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                                        }
                                                    }

                                                    // Mapped original TM questions (never altered)
                                                    val mappedQs = node.mappedTmQuestionIds.mapNotNull { state.tmQuestionsById[it] }
                                                    if (mappedQs.isNotEmpty()) {
                                                        Text("Mapped Official TM Questions (${mappedQs.size})", style = MaterialTheme.typography.labelLarge)
                                                        mappedQs.forEach { q ->
                                                            Card(
                                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                                                                modifier = Modifier.fillMaxWidth()
                                                            ) {
                                                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                        TmStarRatingPill(q.starCount, q.originalStarMark)
                                                                        StatusBadge(q.questionType.label, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                                                        AnswerReadinessPill(q.answerStatus)
                                                                    }
                                                                    Text(q.originalText, style = MaterialTheme.typography.bodySmall)
                                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                                        OutlinedButton(onClick = { onOpenQuestion(q.id) }) {
                                                                            Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                                                            Spacer(modifier = Modifier.width(4.dp))
                                                                            Text("Notes & Study")
                                                                        }
                                                                        Button(
                                                                            onClick = { onWriteHandwrittenAnswer(q.id, state.selectedExam?.id, college.id) },
                                                                            modifier = Modifier.testTag("college_write_answer_${q.id}")
                                                                        ) {
                                                                            Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                                                            Spacer(modifier = Modifier.width(4.dp))
                                                                            Text("Write Answer")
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

                                CollegePrepTab.PLANNER -> collegeStudyPlannerContent(state, viewModel)

                                CollegePrepTab.CIRCULARS_DATES -> {
                                    state.selectedExam?.let { exam ->
                                        item {
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = MaterialTheme.shapes.medium,
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(exam.title, style = MaterialTheme.typography.titleMedium)
                                                    Text("${exam.examType.label} • ${formatEpochDay(exam.startDateEpochDay)} to ${formatEpochDay(exam.endDateEpochDay)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                                    if (exam.circularSummary.isNotBlank()) {
                                                        Text(exam.circularSummary, style = MaterialTheme.typography.bodySmall)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        Text("Subject-Wise Exam Schedule (${state.examSubjects.size})", style = MaterialTheme.typography.titleMedium)
                                    }
                                    items(state.examSubjects, key = { it.id }) { subj ->
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                        ) {
                                            Row(modifier = Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column {
                                                    Text(subj.subjectName, style = MaterialTheme.typography.titleSmall)
                                                    Text("Exam Date: ${formatEpochDay(subj.examDateEpochDay)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                                }
                                                StatusBadge("${subj.maxMarks} Marks", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                            }
                                        }
                                    }

                                    item {
                                        Text("Official Syllabi & Circulars (${state.syllabusDocs.size})", style = MaterialTheme.typography.titleMedium)
                                    }
                                    items(state.syllabusDocs, key = { it.id }) { doc ->
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                    Text(doc.documentName, style = MaterialTheme.typography.titleSmall)
                                                }
                                                Text("${doc.docType.label} • Source: ${doc.sourceLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                if (doc.downloadUrl.isNotBlank()) {
                                                    OutlinedButton(onClick = {
                                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(doc.downloadUrl))) }
                                                    }) {
                                                        Text("Open Official Document")
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (state.practiceTests.isNotEmpty()) {
                                        item {
                                            Text("Published Practice Tests (${state.practiceTests.size})", style = MaterialTheme.typography.titleMedium)
                                        }
                                        items(state.practiceTests, key = { it.id }) { test ->
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = MaterialTheme.shapes.medium,
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                        Text(test.title, style = MaterialTheme.typography.titleSmall)
                                                    }
                                                    Text("${test.subjectName} • ${test.questionIds.size} Questions • ${test.durationMinutes} min • ${test.totalMarks}M", style = MaterialTheme.typography.bodySmall)
                                                    test.questionIds.firstOrNull()?.let { firstQ ->
                                                        OutlinedButton(onClick = { onWriteHandwrittenAnswer(firstQ, state.selectedExam?.id, college.id) }) {
                                                            Text("Start Answering First Question")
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
            }
        }
    }
}
