package com.example.ui.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.domain.model.CollegeExamType
import com.example.domain.model.HandwrittenSubmissionStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.StatMetricCard
import com.example.ui.components.StatusBadge
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedSignAdminScreen(
    viewModel: MedSignAdminViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableStateOf(AdminTab.COLLEGES_EXAMS) }
    var selectedSubmissionId by remember { mutableStateOf<String?>(null) }
    var evalStatusFilter by remember { mutableStateOf<HandwrittenSubmissionStatus?>(null) }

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
                title = "MED SIGN Admin",
                subtitle = "MED SIGN · Faculty & College Examination Console",
                onNavigateBack = onNavigateBack,
                backTestTag = "admin_back_button",
                actions = {
                    if (state.adminAccess.isAdmin) {
                        StatusBadge(
                            text = state.adminAccess.role?.label ?: "Admin",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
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
                LoadingStateView(label = "Verifying MED SIGN Admin RBAC...", modifier = Modifier.align(Alignment.Center))
            } else if (!state.adminAccess.isAdmin) {
                AdminAccessRestrictedView(
                    uid = state.adminAccess.uid,
                    email = state.adminAccess.email,
                    statusNote = state.adminAccess.statusNote,
                    modifier = Modifier.widthIn(max = 680.dp).padding(20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Faculty KPI Summary + College Selector + Tab Switcher
                    item {
                        val pendingEvalCount = state.submissions.count {
                            it.status != HandwrittenSubmissionStatus.DRAFT &&
                                it.status != HandwrittenSubmissionStatus.EVALUATED
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatMetricCard(
                                    label = "Colleges",
                                    value = "${state.colleges.size}",
                                    subtitle = "${state.examinations.size} active exams",
                                    icon = Icons.Filled.School,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMetricCard(
                                    label = "Pending Eval",
                                    value = "$pendingEvalCount",
                                    subtitle = "${state.studentProgress.size} students tracked",
                                    icon = Icons.Filled.AdminPanelSettings,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (state.colleges.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    state.colleges.forEach { col ->
                                        FilterChip(
                                            selected = state.selectedCollege?.id == col.id,
                                            onClick = { viewModel.selectCollege(col.id) },
                                            label = { Text("${col.shortCode} (${col.name.take(18)})") },
                                            modifier = Modifier.testTag("admin_college_chip_${col.id}")
                                        )
                                    }
                                }
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AdminTab.entries.forEach { tab ->
                                    val badgeCount = if (tab == AdminTab.EVALUATION) {
                                        state.submissions.count {
                                            it.status != HandwrittenSubmissionStatus.DRAFT &&
                                                it.status != HandwrittenSubmissionStatus.EVALUATED
                                        }
                                    } else 0
                                    FilterChip(
                                        selected = selectedTab == tab,
                                        onClick = { selectedTab = tab },
                                        label = {
                                            Text(if (badgeCount > 0) "${tab.label} ($badgeCount)" else tab.label)
                                        },
                                        modifier = Modifier.testTag("admin_tab_${tab.name}")
                                    )
                                }
                            }
                        }
                    }

                    when (selectedTab) {
                        AdminTab.COLLEGES_EXAMS -> adminCollegesAndExamsContent(state, viewModel)
                        AdminTab.SYLLABUS_DOCS -> adminSyllabusDocsContent(state, viewModel)
                        AdminTab.MAPPING_TESTS -> adminMappingAndTestsContent(state, viewModel)
                        AdminTab.STUDENTS_PROGRESS -> adminStudentsAndProgressContent(state, viewModel)
                        AdminTab.EVALUATION -> adminEvaluationContent(
                            state = state,
                            selectedSubmissionId = selectedSubmissionId,
                            onSelectSubmission = { selectedSubmissionId = it },
                            statusFilter = evalStatusFilter,
                            onSelectStatusFilter = { evalStatusFilter = it },
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAccessRestrictedView(
    uid: String,
    email: String?,
    statusNote: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth().testTag("admin_access_restricted_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text("MED SIGN Admin Access Restricted", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
            }
            Text(
                text = "Your account (${email ?: "Signed-in User"}) does not have an active verified record in Firestore `/admins/{uid}`. Admin privileges are enforced server-side via Firebase Security Rules.",
                style = MaterialTheme.typography.bodyMedium
            )
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Firebase Auth UID (Status: $statusNote)", style = MaterialTheme.typography.labelMedium)
                    Text(uid, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }
            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("MED SIGN UID", uid))
                    copied = true
                },
                modifier = Modifier.testTag("admin_copy_uid_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (copied) "UID Copied" else "Copy UID for Super Admin")
            }
            Text(
                text = "To grant initial Super Admin access, create document `/admins/$uid` in Firestore with `{ uid, email, role: 'SUPER_ADMIN', assignedCollegeIds: [], active: true, createdAt, updatedAt }`.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.adminCollegesAndExamsContent(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    item {
        CreateCollegeCard(isBusy = state.isBusy, onSave = { name, code, uni, city, open ->
            viewModel.saveCollege(null, name, code, uni, city, open)
        })
    }

    val college = state.selectedCollege
    if (college == null) {
        item {
            EmptyStateView(
                title = "Create Your First Medical College",
                message = "Add a college tenant above to configure MBBS academic years, batches, examinations, and official syllabi.",
                showIllustration = false
            )
        }
        return
    }

    item {
        YearAndBatchCard(
            collegeName = college.shortCode,
            years = state.academicYears,
            batches = state.batches,
            isBusy = state.isBusy,
            onCreateYear = viewModel::createAcademicYear,
            onCreateBatch = viewModel::createBatch
        )
    }

    item {
        CreateExamCard(
            collegeCode = college.shortCode,
            years = state.academicYears,
            batches = state.batches,
            isBusy = state.isBusy,
            onSaveExam = { yId, bId, type, title, startDay, endDay, summary, pub ->
                viewModel.saveExamination(null, yId, bId, type, title, startDay, endDay, summary, pub)
            }
        )
    }

    if (state.examinations.isNotEmpty()) {
        item {
            Text("Examinations in ${college.shortCode} (${state.examinations.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(state.examinations, key = { it.id }) { exam ->
            val selected = state.selectedExam?.id == exam.id
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exam.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${exam.examType.label} • ${formatEpochDay(exam.startDateEpochDay)} to ${formatEpochDay(exam.endDateEpochDay)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            text = if (exam.published) "Published" else "Draft",
                            containerColor = if (exam.published) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (exam.published) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.selectExam(exam.id) }) {
                            Text(if (selected) "Selected Exam" else "Manage Exam")
                        }
                        OutlinedButton(onClick = {
                            viewModel.saveExamination(
                                existingExamId = exam.id,
                                academicYearId = exam.academicYearId,
                                batchId = exam.batchId,
                                examType = exam.examType,
                                title = exam.title,
                                startEpochDay = exam.startDateEpochDay,
                                endEpochDay = exam.endDateEpochDay,
                                circularSummary = exam.circularSummary,
                                published = !exam.published
                            )
                        }) {
                            Text(if (exam.published) "Unpublish" else "Publish")
                        }
                    }
                }
            }
        }
    }

    state.selectedExam?.let { exam ->
        item {
            SubjectExamDateCard(
                examTitle = exam.title,
                examSubjects = state.examSubjects,
                isBusy = state.isBusy,
                onSaveSubject = viewModel::saveExamSubject
            )
        }
    }
}

@Composable
private fun CreateCollegeCard(
    isBusy: Boolean,
    onSave: (String, String, String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var university by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var openCatalog by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Create Medical College Tenant", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("College Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_college_name_input"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Short Code (e.g. ASRAM)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = university, onValueChange = { university = it }, label = { Text("Affiliated Health University (e.g. Dr. NTRUHS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Allow students to self-join via catalog", style = MaterialTheme.typography.bodySmall)
                Switch(checked = openCatalog, onCheckedChange = { openCatalog = it })
            }
            Button(
                onClick = {
                    onSave(name, code, university, city, openCatalog)
                    name = ""
                    code = ""
                    university = ""
                    city = ""
                },
                enabled = name.isNotBlank() && code.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("admin_create_college_button")
            ) {
                Text("Create College")
            }
        }
    }
}

@Composable
private fun YearAndBatchCard(
    collegeName: String,
    years: List<com.example.domain.model.CollegeAcademicYearItem>,
    batches: List<com.example.domain.model.CollegeBatchItem>,
    isBusy: Boolean,
    onCreateYear: (String, Int) -> Unit,
    onCreateBatch: (String, String, Int) -> Unit
) {
    var yearTitle by remember { mutableStateOf("Third MBBS (Phase III Part 1)") }
    var yearOrder by remember { mutableStateOf("3") }
    var batchName by remember { mutableStateOf("MBBS 2022 Batch") }
    var admissionYear by remember { mutableStateOf("2022") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Academic Years (${years.size}) & Batches (${batches.size}) • $collegeName", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = yearTitle, onValueChange = { yearTitle = it }, label = { Text("Academic Year") }, modifier = Modifier.weight(2f), singleLine = true)
                OutlinedTextField(value = yearOrder, onValueChange = { yearOrder = it.filter(Char::isDigit) }, label = { Text("Order") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            OutlinedButton(onClick = { onCreateYear(yearTitle, yearOrder.toIntOrNull() ?: 3) }, enabled = yearTitle.isNotBlank() && !isBusy) {
                Text("Add Academic Year")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = batchName, onValueChange = { batchName = it }, label = { Text("Batch Name") }, modifier = Modifier.weight(2f), singleLine = true)
                OutlinedTextField(value = admissionYear, onValueChange = { admissionYear = it.filter(Char::isDigit) }, label = { Text("Year") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            OutlinedButton(
                onClick = {
                    val yId = years.firstOrNull()?.id ?: "year_3"
                    onCreateBatch(yId, batchName, admissionYear.toIntOrNull() ?: 2022)
                },
                enabled = batchName.isNotBlank() && !isBusy
            ) {
                Text("Add MBBS Batch")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateExamCard(
    collegeCode: String,
    years: List<com.example.domain.model.CollegeAcademicYearItem>,
    batches: List<com.example.domain.model.CollegeBatchItem>,
    isBusy: Boolean,
    onSaveExam: (String, String, CollegeExamType, String, Long, Long, String, Boolean) -> Unit
) {
    var examType by remember { mutableStateOf(CollegeExamType.FIRST_INTERNAL) }
    var title by remember { mutableStateOf("") }
    var startDateStr by remember { mutableStateOf(formatEpochDay(todayEpochDay() + 14L)) }
    var endDateStr by remember { mutableStateOf(formatEpochDay(todayEpochDay() + 24L)) }
    var summary by remember { mutableStateOf("") }
    var publishNow by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Configure Examination ($collegeCode)", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CollegeExamType.entries.forEach { t ->
                    FilterChip(selected = examType == t, onClick = { examType = t }, label = { Text(t.label) })
                }
            }
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Exam Title (e.g. 1st Internal Assessment)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_exam_title_input"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = startDateStr, onValueChange = { startDateStr = it }, label = { Text("Start (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = endDateStr, onValueChange = { endDateStr = it }, label = { Text("End (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Circular Instructions / Exam Rules") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Publish immediately to students", style = MaterialTheme.typography.bodySmall)
                Switch(checked = publishNow, onCheckedChange = { publishNow = it })
            }
            Button(
                onClick = {
                    val startEpoch = parseEpochDayOrDefault(startDateStr, todayEpochDay() + 14L)
                    val endEpoch = parseEpochDayOrDefault(endDateStr, startEpoch + 10)
                    onSaveExam(
                        years.firstOrNull()?.id ?: "year_3",
                        batches.firstOrNull()?.id ?: "batch_default",
                        examType,
                        title,
                        startEpoch,
                        endEpoch.coerceAtLeast(startEpoch),
                        summary,
                        publishNow
                    )
                    title = ""
                    summary = ""
                },
                enabled = title.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("admin_save_exam_button")
            ) {
                Text("Save Examination")
            }
        }
    }
}

@Composable
private fun SubjectExamDateCard(
    examTitle: String,
    examSubjects: List<com.example.domain.model.CollegeExamSubjectItem>,
    isBusy: Boolean,
    onSaveSubject: (String, String, Long, Int, Boolean, Boolean) -> Unit
) {
    var subjectName by remember { mutableStateOf("Community Medicine (PSM)") }
    var dateStr by remember { mutableStateOf(formatEpochDay(todayEpochDay() + 18L)) }
    var maxMarks by remember { mutableStateOf("100") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Subject-Wise Exam Dates • $examTitle", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(value = subjectName, onValueChange = { subjectName = it }, label = { Text("Subject Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = dateStr, onValueChange = { dateStr = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.weight(1.5f))
                OutlinedTextField(value = maxMarks, onValueChange = { maxMarks = it.filter(Char::isDigit) }, label = { Text("Max Marks") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedButton(
                onClick = {
                    val sid = subjectName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "subj" }
                    onSaveSubject(
                        sid,
                        subjectName,
                        parseEpochDayOrDefault(dateStr, todayEpochDay() + 18L),
                        maxMarks.toIntOrNull() ?: 100,
                        true,
                        true
                    )
                },
                enabled = subjectName.isNotBlank() && !isBusy
            ) {
                Text("Save Subject Exam Date")
            }
            examSubjects.forEach { subj ->
                Text(
                    text = "• ${subj.subjectName}: ${formatEpochDay(subj.examDateEpochDay)} (${subj.maxMarks}M)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

private fun utcIsoDateFormat(): SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
        isLenient = false
    }

private fun todayEpochDay(): Long {
    val local = Calendar.getInstance()
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            local.get(Calendar.YEAR),
            local.get(Calendar.MONTH),
            local.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }
    return utc.timeInMillis / MILLIS_PER_DAY
}

internal fun parseEpochDayOrDefault(raw: String, fallback: Long): Long =
    runCatching {
        val parsed = utcIsoDateFormat().parse(raw.trim()) ?: return@runCatching fallback
        parsed.time / MILLIS_PER_DAY
    }.getOrDefault(fallback)

internal fun formatEpochDay(epochDay: Long): String =
    runCatching { utcIsoDateFormat().format(Date(epochDay * MILLIS_PER_DAY)) }.getOrDefault("Day $epochDay")
