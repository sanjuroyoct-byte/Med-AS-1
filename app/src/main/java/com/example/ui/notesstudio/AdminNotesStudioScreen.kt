package com.example.ui.notesstudio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Unpublished
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.AiFlashcardCategory
import com.example.domain.model.NotesStudioWorkflowStatus
import com.example.domain.model.NotesUploadSourceType
import com.example.domain.model.StudioFlashcard
import com.example.domain.model.StudyMaterialPackage
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar

@Composable
fun AdminNotesStudioScreen(
    viewModel: AdminNotesStudioViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showUploadDialog by remember { mutableStateOf(false) }
    var withdrawTarget by remember { mutableStateOf<StudyMaterialPackage?>(null) }
    var deleteTarget by remember { mutableStateOf<StudyMaterialPackage?>(null) }
    var editFlashcardTarget by remember { mutableStateOf<StudioFlashcard?>(null) }
    var showAddFlashcardDialog by remember { mutableStateOf(false) }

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
                title = "MED SIGN AI Notes Studio",
                subtitle = "Admin OCR • Exam Notes • Instant Flashcards",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (state.adminAccess.isAdmin) {
                        IconButton(onClick = { viewModel.refreshAdminAndSync() }) {
                            Icon(Icons.Filled.Sync, contentDescription = "Sync Materials")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (!state.adminAccess.isAdmin) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MedAsSurfaceCard {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(36.dp))
                    Text("Administrator Access Required", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Uploading source notes, verifying OCR, generating MBBS exam-oriented drafts, and approving materials for student publication are restricted to verified Administrators.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onNavigateBack) { Text("Return") }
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
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Upload & Library (${state.packages.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("OCR & Verify") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Exam Notes & Approval") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Flashcards (${state.selectedPackageFlashcards.size})") })
            }

            if (state.isBusy) {
                MedAsSurfaceCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(state.busyLabel.ifBlank { "Processing..." }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            when (selectedTab) {
                0 -> AdminLibraryTab(
                    state = state,
                    onOpenUpload = { showUploadDialog = true },
                    onSelectPackage = { pkgId -> viewModel.selectPackage(pkgId) },
                    onMovePage = { pkgId, from, to -> viewModel.movePage(pkgId, from, to) },
                    onJumpToOcr = { pkgId ->
                        viewModel.selectPackage(pkgId)
                        selectedTab = 1
                    },
                    onDeletePackage = { pkg -> deleteTarget = pkg }
                )

                1 -> AdminOcrVerifyTab(
                    pkg = state.selectedPackage,
                    isBusy = state.isBusy,
                    onRunOcr = { pkgId -> viewModel.runOcrExtraction(pkgId) },
                    onVerifyOcr = { pkgId, text, note -> viewModel.verifyOcrText(pkgId, text, note) },
                    onProceedToNotes = { selectedTab = 2 }
                )

                2 -> AdminExamNotesApprovalTab(
                    pkg = state.selectedPackage,
                    versions = state.selectedPackageVersions,
                    isBusy = state.isBusy,
                    onGenerate = { pkgId, marks -> viewModel.generateNotesAndFlashcards(pkgId, marks) },
                    onSaveSummaryEdit = { pkg, newSummary, note ->
                        val bundle = pkg.examNotes ?: return@AdminExamNotesApprovalTab
                        viewModel.saveEditedExamNotes(pkg.packageId, bundle.copy(topicSummary = newSummary), note)
                    },
                    onApprovePublish = { pkgId -> viewModel.approveAndPublish(pkgId, "Faculty verified and approved for student study.") },
                    onWithdraw = { pkg -> withdrawTarget = pkg }
                )

                3 -> AdminFlashcardsStudioTab(
                    pkg = state.selectedPackage,
                    cards = state.selectedPackageFlashcards,
                    onAddCard = { showAddFlashcardDialog = true },
                    onEditCard = { editFlashcardTarget = it }
                )
            }
        }
    }

    if (showUploadDialog) {
        AdminNotesUploadDialog(
            state = state,
            onSelectYear = viewModel::selectYear,
            onDismiss = { showUploadDialog = false },
            onSubmit = { yearId, yearLabel, subjId, subjName, unit, chap, topic, subtopic, schedId, srcType, marks, uris ->
                viewModel.uploadNotesFromUris(
                    mbbsYearId = yearId,
                    mbbsYearLabel = yearLabel,
                    subjectId = subjId,
                    subjectName = subjName,
                    unitTitle = unit,
                    chapterTitle = chap,
                    topicTitle = topic,
                    subtopicTitle = subtopic,
                    linkedScheduleTopicId = schedId,
                    sourceType = srcType,
                    configuredMarkPatterns = marks,
                    uris = uris
                )
                showUploadDialog = false
            }
        )
    }

    withdrawTarget?.let { pkg ->
        var reason by remember(pkg.packageId) { mutableStateOf("Updating medical details after faculty review") }
        AlertDialog(
            onDismissRequest = { withdrawTarget = null },
            title = { Text("Withdraw Published Material") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Withdrawing '${pkg.topicTitle}' immediately hides its notes and flashcards from all students while preserving version history.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Audit Reason (Required)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.withdrawMaterial(pkg.packageId, reason)
                        withdrawTarget = null
                    },
                    enabled = reason.trim().isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Withdraw") }
            },
            dismissButton = {
                TextButton(onClick = { withdrawTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { pkg ->
        var reason by remember(pkg.packageId) { mutableStateOf("Replaced by updated faculty notes") }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Study Material Package") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Delete '${pkg.topicTitle}' and its ${pkg.pages.size} source page(s)? A deletion audit entry will be preserved in version history.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Deletion Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMaterial(pkg.packageId, reason)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    val activePkg = state.selectedPackage
    if ((showAddFlashcardDialog || editFlashcardTarget != null) && activePkg != null) {
        val editing = editFlashcardTarget
        var category by remember(editing?.cardId) { mutableStateOf(editing?.category ?: AiFlashcardCategory.QA_CARD) }
        var front by remember(editing?.cardId) { mutableStateOf(editing?.frontQuestion ?: "") }
        var back by remember(editing?.cardId) { mutableStateOf(editing?.backAnswer ?: "") }
        var pageRefText by remember(editing?.cardId) { mutableStateOf(editing?.sourcePageRef?.toString() ?: "1") }
        var basis by remember(editing?.cardId) { mutableStateOf(editing?.uploadedSourceBasis ?: "") }
        var isSupp by remember(editing?.cardId) { mutableStateOf(editing?.isAiSupplementary ?: false) }

        AlertDialog(
            onDismissRequest = {
                showAddFlashcardDialog = false
                editFlashcardTarget = null
            },
            title = { Text(if (editing == null) "Add Study Flashcard" else "Edit Flashcard") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiFlashcardCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = front,
                        onValueChange = { front = it },
                        label = { Text("Front Question / Prompt") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = back,
                        onValueChange = { back = it },
                        label = { Text("Back Answer") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    OutlinedTextField(
                        value = pageRefText,
                        onValueChange = { pageRefText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Source Page # (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = basis,
                        onValueChange = { basis = it },
                        label = { Text("Uploaded Source Basis") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isSupp,
                            onClick = { isSupp = false },
                            label = { Text("Uploaded Source") }
                        )
                        FilterChip(
                            selected = isSupp,
                            onClick = { isSupp = true },
                            label = { Text("AI Supplementary") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveAdminFlashcard(
                            packageId = activePkg.packageId,
                            cardId = editing?.cardId,
                            category = category,
                            front = front,
                            back = back,
                            sourcePageRef = pageRefText.toIntOrNull(),
                            basis = basis,
                            isSupplementary = isSupp
                        )
                        showAddFlashcardDialog = false
                        editFlashcardTarget = null
                    },
                    enabled = front.isNotBlank() && back.isNotBlank()
                ) { Text("Save Card") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddFlashcardDialog = false
                    editFlashcardTarget = null
                }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminLibraryTab(
    state: AdminNotesStudioUiState,
    onOpenUpload: () -> Unit,
    onSelectPackage: (String) -> Unit,
    onMovePage: (String, Int, Int) -> Unit,
    onJumpToOcr: (String) -> Unit,
    onDeletePackage: (StudyMaterialPackage) -> Unit
) {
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
                Text("Free-Tier AI & Storage Guardrails", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Model: ${state.costAndLimits.primaryModel} (Fallback: ${state.costAndLimits.fallbackModel}) • Limits: max ${state.costAndLimits.maxPagesPerUpload} pages, ${state.costAndLimits.maxFileSizeMb} MB/file, ${state.costAndLimits.maxImageDimensionPx}px resize • Paid billing activated: NO.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onOpenUpload, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Upload Notes (Images / PDF / Handwritten)")
                }
            }
        }

        if (state.packages.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text("No Uploaded Study Material Yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Upload handwritten pages, printed notes, or PDFs mapped to an MBBS year, subject, chapter, topic, and scheduled class topic to run OCR and generate exam-oriented notes & flashcards.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.packages, key = { it.packageId }) { pkg ->
                val isSelected = pkg.packageId == state.selectedPackageId
                MedAsSurfaceCard(
                    borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${pkg.mbbsYearLabel} • ${pkg.subjectName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                pkg.topicTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${pkg.unitTitle.ifBlank { "Unit" }} • ${pkg.chapterTitle}${if (pkg.subtopicTitle.isNotBlank()) " • ${pkg.subtopicTitle}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = when (pkg.workflowStatus) {
                                NotesStudioWorkflowStatus.APPROVED_PUBLISHED -> MaterialTheme.colorScheme.secondaryContainer
                                NotesStudioWorkflowStatus.WITHDRAWN -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.tertiaryContainer
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = pkg.workflowStatus.label,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        "v${pkg.versionNumber} • ${pkg.pages.size} page(s) • ${pkg.sourceType.label} • Marks: ${pkg.configuredMarkPatterns.joinToString("/")}M • ${pkg.flashcardCount} flashcards",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isSelected && pkg.pages.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Original Uploaded Page Order", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        pkg.pages.forEachIndexed { idx, page ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Page ${page.pageOrder}: ${page.fileName} (${page.fileSizeBytes / 1024} KB)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Row {
                                    IconButton(
                                        onClick = { onMovePage(pkg.packageId, idx, idx - 1) },
                                        enabled = idx > 0
                                    ) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(16.dp)) }
                                    IconButton(
                                        onClick = { onMovePage(pkg.packageId, idx, idx + 1) },
                                        enabled = idx < pkg.pages.lastIndex
                                    ) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(16.dp)) }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onSelectPackage(pkg.packageId) }, modifier = Modifier.weight(1f)) {
                            Text(if (isSelected) "Selected" else "Inspect Pages")
                        }
                        Button(onClick = { onJumpToOcr(pkg.packageId) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("OCR & Notes")
                        }
                        IconButton(onClick = { onDeletePackage(pkg) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOcrVerifyTab(
    pkg: StudyMaterialPackage?,
    isBusy: Boolean,
    onRunOcr: (String) -> Unit,
    onVerifyOcr: (String, String, String) -> Unit,
    onProceedToNotes: () -> Unit
) {
    if (pkg == null) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            MedAsSurfaceCard {
                Text("Select or upload a note package in Tab 1 first.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    var editedOcrText by remember(pkg.packageId, pkg.ocrExtraction?.extractedFullText) {
        mutableStateOf(pkg.ocrExtraction?.extractedFullText.orEmpty())
    }
    var verificationNote by remember(pkg.packageId) {
        mutableStateOf(pkg.ocrExtraction?.adminVerificationNote.orEmpty().ifBlank { "Reviewed handwritten terms & diagram labels against uploaded pages." })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MedAsSurfaceCard {
                Text("OCR & Vision Extraction — ${pkg.topicTitle}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Preserves headings, tables, formulas, medical terms, and diagram labels across ${pkg.pages.size} ordered page(s). Never guesses illegible words — marks unclear handwriting explicitly as [UNREADABLE].",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { onRunOcr(pkg.packageId) },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pkg.ocrExtraction == null) "Run AI OCR / Vision Extraction" else "Re-Run AI OCR Extraction")
                }
            }
        }

        val ocr = pkg.ocrExtraction
        if (ocr != null) {
            if (ocr.unclearSections.isNotEmpty() || ocr.qualityWarnings.isNotEmpty()) {
                item {
                    MedAsSurfaceCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text("Unclear Handwriting / Unreadable Sections Flagged", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        ocr.unclearSections.forEach { u ->
                            Text(
                                "• Page ${u.pageNumber} (${u.locationHint.ifBlank { "Section" }}): ${u.reason} — \"${u.rawSnippet}\"",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        ocr.qualityWarnings.forEach { w ->
                            Text("• Warning: $w", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (ocr.extractedDiagrams.isNotEmpty() || ocr.extractedTables.isNotEmpty() || ocr.recognizedFormulas.isNotEmpty()) {
                item {
                    MedAsSurfaceCard {
                        Text("Structured Elements Detected", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (ocr.recognizedHeadings.isNotEmpty()) {
                            Text("Headings: ${ocr.recognizedHeadings.joinToString(" • ")}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (ocr.recognizedFormulas.isNotEmpty()) {
                            Text("Formulas: ${ocr.recognizedFormulas.joinToString(" | ")}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (ocr.medicalTerminology.isNotEmpty()) {
                            Text("Medical Terms: ${ocr.medicalTerminology.take(15).joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                        }
                        ocr.extractedDiagrams.forEach { d ->
                            Text(
                                "Diagram (p.${d.pageNumber}): ${d.diagramTitle} — Labels: ${d.labels.joinToString(", ")}${if (d.needsManualReview) " [REVIEW]" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        ocr.extractedTables.forEach { t ->
                            Text("Table (p.${t.pageNumber}): ${t.title} (${t.headers.joinToString(" | ")})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                MedAsSurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            if (ocr.isVerifiedByAdmin) Icons.Filled.Verified else Icons.Filled.Edit,
                            contentDescription = null,
                            tint = if (ocr.isVerifiedByAdmin) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            if (ocr.isVerifiedByAdmin) "Admin-Verified OCR Text" else "Verify & Correct Extracted OCR Text",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = editedOcrText,
                        onValueChange = { editedOcrText = it },
                        label = { Text("Extracted Note Content (Editable by Admin)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 7
                    )
                    OutlinedTextField(
                        value = verificationNote,
                        onValueChange = { verificationNote = it },
                        label = { Text("Admin Verification Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onVerifyOcr(pkg.packageId, editedOcrText, verificationNote) },
                            enabled = !isBusy && editedOcrText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Verify OCR")
                        }
                        if (ocr.isVerifiedByAdmin) {
                            OutlinedButton(onClick = onProceedToNotes, modifier = Modifier.weight(1f)) {
                                Text("Generate Notes →")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminExamNotesApprovalTab(
    pkg: StudyMaterialPackage?,
    versions: List<com.example.domain.model.StudyMaterialVersionRecord>,
    isBusy: Boolean,
    onGenerate: (String, List<Int>) -> Unit,
    onSaveSummaryEdit: (StudyMaterialPackage, String, String) -> Unit,
    onApprovePublish: (String) -> Unit,
    onWithdraw: (StudyMaterialPackage) -> Unit
) {
    if (pkg == null) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            MedAsSurfaceCard { Text("Select a note package first.", style = MaterialTheme.typography.bodyMedium) }
        }
        return
    }

    val selectedMarks = remember(pkg.packageId) {
        mutableStateListOf<Int>().apply { addAll(pkg.configuredMarkPatterns.ifEmpty { listOf(2, 5, 10, 15) }) }
    }
    var summaryEdit by remember(pkg.packageId, pkg.examNotes?.topicSummary) {
        mutableStateOf(pkg.examNotes?.topicSummary.orEmpty())
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MedAsSurfaceCard {
                Text("Generate MBBS Exam-Oriented Notes & Instant Flashcards", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Select university mark patterns. Generated drafts remain UNPUBLISHED until Admin explicitly approves & publishes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 5, 10, 15).forEach { m ->
                        val active = m in selectedMarks
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active && selectedMarks.size > 1) selectedMarks.remove(m)
                                else if (!active) selectedMarks.add(m)
                            },
                            label = { Text("$m Marks") }
                        )
                    }
                }
                Button(
                    onClick = { onGenerate(pkg.packageId, selectedMarks.toList()) },
                    enabled = !isBusy && pkg.ocrExtraction?.isVerifiedByAdmin == true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(if (pkg.examNotes == null) Icons.Filled.AutoAwesome else Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pkg.examNotes == null) "Generate Exam Notes & Flashcards" else "Regenerate Draft Notes & Flashcards")
                }
                if (pkg.ocrExtraction?.isVerifiedByAdmin != true) {
                    Text(
                        "Verify extracted OCR in Tab 2 to unlock exam note generation.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        val notes = pkg.examNotes
        if (notes != null) {
            if (notes.medicallyQuestionableFlags.isNotEmpty()) {
                item {
                    MedAsSurfaceCard(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)) {
                        Text("Medically Questionable / Manual Review Flags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        notes.medicallyQuestionableFlags.forEach { flag ->
                            Text("• $flag", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                MedAsSurfaceCard {
                    Text("Admin Approval & Publication Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Current Status: ${pkg.workflowStatus.label} (v${pkg.versionNumber}) • Model: ${notes.modelUsed}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = summaryEdit,
                        onValueChange = { summaryEdit = it },
                        label = { Text("Editable Topic Overview") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSaveSummaryEdit(pkg, summaryEdit, "Admin refined topic summary.") },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) { Text("Save Edit") }

                        if (pkg.workflowStatus != NotesStudioWorkflowStatus.APPROVED_PUBLISHED) {
                            Button(
                                onClick = { onApprovePublish(pkg.packageId) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Approve & Publish")
                            }
                        } else {
                            Button(
                                onClick = { onWithdraw(pkg) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Unpublished, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Withdraw")
                            }
                        }
                    }
                }
            }

            items(notes.sections) { sec ->
                MedAsSurfaceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(sec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (sec.sourcePageRefs.isNotEmpty()) {
                            Text("Pages: ${sec.sourcePageRefs.joinToString(",")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (sec.uploadedSourcePoints.isNotEmpty()) {
                        Text("FROM UPLOADED NOTES:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        sec.uploadedSourcePoints.forEach { pt ->
                            Text("• $pt", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (sec.supplementaryAiExplanations.isNotEmpty()) {
                        Text("SUPPLEMENTARY AI EXPLANATION:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                        sec.supplementaryAiExplanations.forEach { pt ->
                            Text("◦ $pt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (sec.flaggedForManualReview) {
                        Text("Manual Review Flag: ${sec.reviewFlagReason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            item {
                MedAsSurfaceCard {
                    Text("Mark-Wise Answers Preview (${notes.markWiseAnswers.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    notes.markWiseAnswers.forEach { ans ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("${ans.marks}-Mark Pattern: ${ans.questionPrompt}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(ans.openingStatement, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        item {
            MedAsSurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Version History (${versions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                if (versions.isEmpty()) {
                    Text("No version records yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    versions.forEach { v ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("v${v.versionNumber} • ${v.action} • ${v.actorName}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("${v.summary} (${AcademicDateUtils.formatDateTime(v.timestampEpochMs)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminFlashcardsStudioTab(
    pkg: StudyMaterialPackage?,
    cards: List<StudioFlashcard>,
    onAddCard: () -> Unit,
    onEditCard: (StudioFlashcard) -> Unit
) {
    if (pkg == null) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            MedAsSurfaceCard { Text("Select a note package first.", style = MaterialTheme.typography.bodyMedium) }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            MedAsSurfaceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Instant AI Flashcards (${cards.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (pkg.workflowStatus == NotesStudioWorkflowStatus.APPROVED_PUBLISHED) "Published to students" else "Draft (unpublished until Admin approves package)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(onClick = onAddCard) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Card")
                    }
                }
            }
        }

        itemsIndexed(cards, key = { _, c -> c.cardId }) { idx, card ->
            MedAsSurfaceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "#${idx + 1} • ${card.category.label} • ${if (card.isAiSupplementary) "AI Supplementary" else "Uploaded Source${card.sourcePageRef?.let { " p.$it" } ?: ""}"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onEditCard(card) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit Card", modifier = Modifier.size(18.dp))
                    }
                }
                Text("Q: ${card.frontQuestion}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("A: ${card.backAnswer}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AdminNotesUploadDialog(
    state: AdminNotesStudioUiState,
    onSelectYear: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (
        yearId: String,
        yearLabel: String,
        subjectId: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        linkedScheduleTopicId: String?,
        sourceType: NotesUploadSourceType,
        configuredMarkPatterns: List<Int>,
        uris: List<Uri>
    ) -> Unit
) {
    val selectedYear = state.academicYears.firstOrNull { it.id == state.selectedYearId } ?: state.academicYears.firstOrNull()
    var selectedSubjectId by remember(state.subjectsForSelectedYear) {
        mutableStateOf(state.subjectsForSelectedYear.firstOrNull()?.id ?: "subj_ent")
    }
    var selectedSubjectName by remember(state.subjectsForSelectedYear) {
        mutableStateOf(state.subjectsForSelectedYear.firstOrNull()?.name ?: "Otorhinolaryngology (ENT)")
    }
    var unitTitle by remember { mutableStateOf("Unit I") }
    var chapterTitle by remember { mutableStateOf("") }
    var topicTitle by remember { mutableStateOf("") }
    var subtopicTitle by remember { mutableStateOf("") }
    var linkedScheduleId by remember { mutableStateOf<String?>(null) }
    var sourceType by remember { mutableStateOf(NotesUploadSourceType.HANDWRITTEN_NOTES) }
    val marks = remember { mutableStateListOf(2, 5, 10, 15) }
    val selectedUris = remember { mutableStateListOf<Uri>() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        selectedUris.clear()
        selectedUris.addAll(uris.take(12))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Upload Study Notes (Multi-Page)") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text("MBBS Year", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.academicYears.forEach { yr ->
                            FilterChip(
                                selected = yr.id == state.selectedYearId,
                                onClick = { onSelectYear(yr.id) },
                                label = { Text(yr.shortLabel) }
                            )
                        }
                    }
                }
                item {
                    Text("Subject", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.subjectsForSelectedYear.forEach { row ->
                            FilterChip(
                                selected = row.id == selectedSubjectId,
                                onClick = {
                                    selectedSubjectId = row.id
                                    selectedSubjectName = row.name
                                },
                                label = { Text(row.shortCode) }
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(value = unitTitle, onValueChange = { unitTitle = it }, label = { Text("Unit") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = chapterTitle, onValueChange = { chapterTitle = it }, label = { Text("Chapter *") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = topicTitle, onValueChange = { topicTitle = it }, label = { Text("Topic *") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = subtopicTitle, onValueChange = { subtopicTitle = it }, label = { Text("Subtopic (Optional)") }, modifier = Modifier.fillMaxWidth())
                }
                if (state.scheduleTopics.isNotEmpty()) {
                    item {
                        Text("Link to Assigned Schedule Topic", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = linkedScheduleId == null,
                                onClick = { linkedScheduleId = null },
                                label = { Text("Unlinked") }
                            )
                            state.scheduleTopics.take(8).forEach { st ->
                                FilterChip(
                                    selected = linkedScheduleId == st.id,
                                    onClick = {
                                        linkedScheduleId = st.id
                                        if (chapterTitle.isBlank()) chapterTitle = st.chapterTitle
                                        if (topicTitle.isBlank()) topicTitle = st.topicTitle
                                        selectedSubjectId = st.subjectId
                                        selectedSubjectName = st.subjectName
                                    },
                                    label = { Text("${st.subjectName}: ${st.topicTitle.take(20)}") }
                                )
                            }
                        }
                    }
                }
                item {
                    Text("Source Type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NotesUploadSourceType.entries.forEach { t ->
                            FilterChip(
                                selected = sourceType == t,
                                onClick = { sourceType = t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("image/*", "application/pdf", "text/plain")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectedUris.isEmpty()) "Select Images / PDF Pages (Max 12)" else "${selectedUris.size} File(s) Selected (Order Preserved)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        selectedYear?.id ?: "year_3",
                        selectedYear?.title ?: "Third MBBS",
                        selectedSubjectId,
                        selectedSubjectName,
                        unitTitle,
                        chapterTitle,
                        topicTitle,
                        subtopicTitle,
                        linkedScheduleId,
                        sourceType,
                        marks.toList(),
                        selectedUris.toList()
                    )
                },
                enabled = chapterTitle.isNotBlank() && topicTitle.isNotBlank() && selectedUris.isNotEmpty()
            ) { Text("Upload") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
