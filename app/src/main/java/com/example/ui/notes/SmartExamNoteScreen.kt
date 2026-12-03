package com.example.ui.notes

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.pdf.LargePdfPageExtractor
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.SmartExamNote
import com.example.domain.model.UiState
import com.example.ui.components.ComparisonTableCard
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FlowchartBlockCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedicalDiagramCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmStarRatingPill
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartExamNoteScreen(
    viewModel: SmartExamNoteViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onPdfSelected(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val code = (state as? UiState.Success)?.data?.subject?.shortCode ?: "Smart Note"
                    Text("$code • Smart Exam Note", maxLines = 1)
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("smart_note_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    val bookmarked = (state as? UiState.Success)?.data?.question?.isBookmarked
                    if (bookmarked != null) {
                        IconButton(
                            onClick = viewModel::toggleBookmark,
                            modifier = Modifier.testTag("smart_note_bookmark_button")
                        ) {
                            Icon(
                                imageVector = if (bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (bookmarked) "Remove bookmark" else "Bookmark"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val uiState = state) {
                is UiState.Loading -> LoadingStateView(modifier = Modifier.align(Alignment.Center))
                is UiState.Error -> ErrorStateView(
                    message = uiState.message,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .padding(20.dp)
                )
                is UiState.Success -> {
                    val data = uiState.data
                    val activeNote = data.activeNote

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 10.dp,
                            bottom = 32.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Original Question Header Card (always verbatim)
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TmStarRatingPill(
                                            starCount = data.question.starCount,
                                            originalStarMark = data.question.originalStarMark
                                        )
                                        StatusBadge(
                                            text = data.question.questionType.label,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        data.question.marksHint?.let {
                                            StatusBadge(
                                                text = it,
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        if (activeNote != null) {
                                            StatusBadge(
                                                text = if (data.isInbuiltFallback) {
                                                    "Inbuilt Offline"
                                                } else if (activeNote.generationStatus == NoteGenerationStatus.READY_COMPLETE) {
                                                    "Saved Offline v${activeNote.contentVersion}"
                                                } else {
                                                    "Inbuilt Offline"
                                                },
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                    }
                                    Text(
                                        text = data.question.originalText,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${data.subject?.name ?: ""} • ${data.chapter?.title ?: ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AssistChip(
                                            onClick = viewModel::toggleRevisionBook,
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (data.isInRevisionBook) {
                                                        Icons.Filled.CheckCircle
                                                    } else {
                                                        Icons.Filled.BookmarkAdd
                                                    },
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    if (data.isInRevisionBook) "In Revision Book" else "Save to Revision Book"
                                                )
                                            },
                                            modifier = Modifier.testTag("smart_note_revision_book_chip")
                                        )
                                        AssistChip(
                                            onClick = viewModel::createFlashcard,
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Style,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text("Create Flashcard") },
                                            modifier = Modifier.testTag("smart_note_flashcard_chip")
                                        )
                                        AssistChip(
                                            onClick = viewModel::addToTodayStudyPlan,
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.CalendarToday,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text("Add to Plan") },
                                            modifier = Modifier.testTag("smart_note_add_plan_chip")
                                        )
                                    }
                                }
                            }
                        }

                        // Adaptive Marks Length Selector
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Answer Length & Marks Format",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(ExamMarksOption.entries) { option ->
                                        val isCached = option.marks in data.cachedMarksSet
                                        FilterChip(
                                            selected = data.selectedMarks == option,
                                            onClick = { viewModel.selectMarks(option) },
                                            label = {
                                                Text(
                                                    if (isCached) "${option.label} ✓" else option.label
                                                )
                                            },
                                            modifier = Modifier.testTag("marks_chip_${option.marks}")
                                        )
                                    }
                                }
                                Text(
                                    text = "${data.selectedMarks.label}: ${data.selectedMarks.formatLabel} • All formats ready offline",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Non-blocking Status Banner (never blanks or replaces cached content!)
                        if (data.isInspectingPdf) {
                            item {
                                NonBlockingBackgroundBanner(
                                    message = "Inspecting PDF pages locally (zero memory overload even for 500 MB notes)..."
                                )
                            }
                        }
                        if (data.isGeneratingNote) {
                            item {
                                NonBlockingBackgroundBanner(
                                    message = when {
                                        activeNote == null ->
                                            "Generating ${data.selectedMarks.label} Smart Exam Note in background..."
                                        data.isInbuiltFallback ->
                                            "Inbuilt offline answer shown below. Enhancing with optional AI expansion..."
                                        else ->
                                            "Updating v${activeNote.contentVersion} notes in background (verified note preserved)..."
                                    }
                                )
                            }
                        }

                        data.statusNotice?.let { notice ->
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.OfflinePin,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = notice,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        IconButton(onClick = viewModel::dismissNotice) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Dismiss notice",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (data.noteError != null && !data.isGeneratingNote) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (activeNote != null) {
                                                "Update issue (cached note preserved): ${data.noteError}"
                                            } else {
                                                data.noteError
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = viewModel::generateSmartNote) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }

                        // Honest Empty Cache State -> optional Generate or Queue CTA
                        if (activeNote == null) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "No Prepared ${data.selectedMarks.label} Notes Cached Yet",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "We haven't pre-generated or cached a ${data.selectedMarks.label} answer for this question yet. You can generate full 3-level exam notes now (requires internet) or add it to the priority preparation queue.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = viewModel::generateSmartNote,
                                            enabled = !data.isGeneratingNote,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("generate_smart_note_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                if (data.isGeneratingNote) {
                                                    "Generating ${data.selectedMarks.label} Notes..."
                                                } else {
                                                    "Generate Notes (${data.selectedMarks.label})"
                                                }
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                            enabled = !data.isGeneratingNote,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("import_pdf_note_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PictureAsPdf,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Import from Study PDF (Marrow / Notes)")
                                        }
                                        Text(
                                            text = "Supports both compact PDFs (<= 15 MB) and large 500 MB coaching/Marrow textbooks via topic page-range extraction (up to 10 pages per question).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = viewModel::addToPreparationQueue,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("enqueue_smart_note_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Queue,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Add to Background Prep Queue")
                                        }
                                    }
                                }
                            }
                        } else {
                            // Cached / Instant Content Displayed Immediately (Text First, Diagrams Lazy-Loaded Below)
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TabRow(
                                        selectedTabIndex = data.selectedLevel.level - 1,
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ) {
                                        ExplanationLevel.entries.forEach { level ->
                                            Tab(
                                                selected = data.selectedLevel == level,
                                                onClick = { viewModel.selectLevel(level) },
                                                text = {
                                                    Text(
                                                        text = when (level) {
                                                            ExplanationLevel.UNDERSTAND -> "1. Understand"
                                                            ExplanationLevel.LEARN -> "2. Learn"
                                                            ExplanationLevel.WRITE_IN_EXAM -> "3. Exam"
                                                        },
                                                        maxLines = 1
                                                    )
                                                },
                                                modifier = Modifier.testTag("level_tab_${level.level}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = data.selectedLevel.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Quick-jump banner when labelled exam diagrams are available
                            if (activeNote.diagrams.isNotEmpty()) {
                                val topExtraCount =
                                    (if (data.isInspectingPdf) 1 else 0) +
                                        (if (data.isGeneratingNote) 1 else 0) +
                                        (if (data.statusNotice != null) 1 else 0) +
                                        (if (data.noteError != null && !data.isGeneratingNote) 1 else 0)
                                val levelTextCount = when (data.selectedLevel) {
                                    ExplanationLevel.UNDERSTAND, ExplanationLevel.LEARN -> 1
                                    ExplanationLevel.WRITE_IN_EXAM -> activeNote.sections.size
                                }
                                val flowchartCount =
                                    if (activeNote.flowchart?.steps?.isNotEmpty() == true) 1 else 0
                                val diagramsHeaderIndex =
                                    4 + topExtraCount + levelTextCount + flowchartCount + activeNote.comparisonTables.size

                                item {
                                    Surface(
                                        onClick = {
                                            coroutineScope.launch {
                                                listState.animateScrollToItem(diagramsHeaderIndex)
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("jump_to_diagrams_button"),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.AccountTree,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "${activeNote.diagrams.size} Labelled Exam Diagram(s) Included",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                            Text(
                                                text = "Jump to Diagrams ↓",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }

                            // Active Level Text First
                            when (data.selectedLevel) {
                                ExplanationLevel.UNDERSTAND -> {
                                    item {
                                        LevelNarrativeCard(
                                            badge = "Level 1 • Simple English & Concept Intuition",
                                            body = activeNote.level1Understand
                                        )
                                    }
                                }

                                ExplanationLevel.LEARN -> {
                                    item {
                                        LevelNarrativeCard(
                                            badge = "Level 2 • Complete Medical Mechanism & Correlation",
                                            body = activeNote.level2Learn
                                        )
                                    }
                                }

                                ExplanationLevel.WRITE_IN_EXAM -> {
                                    items(activeNote.sections) { section ->
                                        ExamSectionCard(section = section)
                                    }
                                }
                            }

                            // Flowchart (if relevant)
                            activeNote.flowchart?.let { fc ->
                                if (fc.steps.isNotEmpty()) {
                                    item {
                                        FlowchartBlockCard(flowchart = fc)
                                    }
                                }
                            }

                            // Comparison / Classification Tables (if relevant)
                            items(activeNote.comparisonTables) { table ->
                                ComparisonTableCard(table = table)
                            }

                            // Lazy-loaded Colourful Medical Diagrams (rendered below cached text)
                            if (activeNote.diagrams.isNotEmpty()) {
                                item(key = "diagrams_header") {
                                    Text(
                                        text = "Labelled Medical Diagrams (${activeNote.diagrams.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                items(activeNote.diagrams, key = { it.id }) { diagram ->
                                    MedicalDiagramCard(
                                        diagram = diagram,
                                        isGeneratingImage = data.generatingDiagramId == diagram.id,
                                        imageErrorMessage = data.diagramErrors[diagram.id],
                                        onGenerateIllustration = {
                                            viewModel.generateDiagramIllustration(diagram.id)
                                        }
                                    )
                                }
                            }

                            // Viva & Practical Pearls
                            if (activeNote.vivaPearls.isNotEmpty()) {
                                item {
                                    VivaPearlsCard(pearls = activeNote.vivaPearls)
                                }
                            }

                            // Smart Update, PDF Synthesis, Metadata & Verification Footer
                            item {
                                NoteFooterActions(
                                    note = activeNote,
                                    isInbuiltFallback = data.isInbuiltFallback,
                                    isUpdating = data.isGeneratingNote,
                                    onToggleVerified = { viewModel.toggleVerified(activeNote) },
                                    onUpdateNotes = viewModel::generateSmartNote,
                                    onImportFromPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                    onRestorePreviousVerified = viewModel::restorePreviousVerified
                                )
                            }
                        }
                    }
                    data.largePdfSelection?.let { pdfSel ->
                        LargePdfPageRangeDialog(
                            selection = pdfSel,
                            onRangeChanged = viewModel::updateLargePdfRange,
                            onPreviewPage = viewModel::previewLargePdfPage,
                            onConfirm = viewModel::confirmLargePdfExtraction,
                            onDismiss = viewModel::dismissLargePdfDialog
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LargePdfPageRangeDialog(
    selection: LargePdfSelectionState,
    onRangeChanged: (Int, Int) -> Unit,
    onPreviewPage: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var startText by remember(selection.metadata.uri) { mutableStateOf(selection.startPage.toString()) }
    var endText by remember(selection.metadata.uri) { mutableStateOf(selection.endPage.toString()) }
    var previewInput by remember(selection.previewPageNumber) { mutableStateOf(selection.previewPageNumber.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Large Study PDF • Select Topic Pages") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${selection.metadata.displayName}\n${selection.metadata.sizeMbLabel} • ${selection.metadata.pageCount} pages",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "To handle large 500 MB notes smoothly offline, pick the topic's page range (up to ${LargePdfPageExtractor.MAX_PAGES_PER_EXTRACTION} pages at once). Only those pages are rendered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { raw ->
                            startText = raw.filter { it.isDigit() }
                            val s = startText.toIntOrNull()
                            val e = endText.toIntOrNull()
                            if (s != null && e != null) onRangeChanged(s, e)
                        },
                        label = { Text("Start Page") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("large_pdf_start_page_input")
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { raw ->
                            endText = raw.filter { it.isDigit() }
                            val s = startText.toIntOrNull()
                            val e = endText.toIntOrNull()
                            if (s != null && e != null) onRangeChanged(s, e)
                        },
                        label = { Text("End Page") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("large_pdf_end_page_input")
                    )
                }

                selection.rangeError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Live Page Preview Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = previewInput,
                        onValueChange = { previewInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Preview Pg") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val p = previewInput.toIntOrNull() ?: selection.startPage
                            onPreviewPage(p)
                        },
                        modifier = Modifier.testTag("large_pdf_preview_button")
                    ) {
                        Text("Load Page")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 220.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selection.isLoadingPreview) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    } else if (selection.previewBitmap != null) {
                        Image(
                            bitmap = selection.previewBitmap.asImageBitmap(),
                            contentDescription = "Preview of PDF page ${selection.previewPageNumber}",
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text(
                            text = "Tap Load Page to preview before extracting",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = selection.rangeError == null &&
                    startText.toIntOrNull() != null &&
                    endText.toIntOrNull() != null,
                modifier = Modifier.testTag("large_pdf_extract_confirm_button")
            ) {
                Text("Extract & Synthesize")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun NonBlockingBackgroundBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("background_generation_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LevelNarrativeCard(
    badge: String,
    body: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusBadge(
                text = badge,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamSectionCard(section: ExamNoteSection) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = section.heading,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            if (section.summary.isNotBlank()) {
                Text(
                    text = section.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            section.bulletPoints.forEach { bullet ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (section.keyTerms.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Underline in Exam:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        section.keyTerms.forEach { term ->
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = term,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VivaPearlsCard(pearls: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Viva & Practical High-Yield Pearls",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            pearls.forEach { pearl ->
                Text(
                    text = "• $pearl",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteFooterActions(
    note: SmartExamNote,
    isInbuiltFallback: Boolean,
    isUpdating: Boolean,
    onToggleVerified: () -> Unit,
    onUpdateNotes: () -> Unit,
    onImportFromPdf: () -> Unit,
    onRestorePreviousVerified: () -> Unit
) {
    val updatedText = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(note.generatedAtEpochMs))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isInbuiltFallback) {
                    "Inbuilt Offline Answer & Diagrams • ${note.marks}M Ready Without Internet"
                } else {
                    "Saved Offline • v${note.contentVersion} • ${note.generationStatus.label} • Updated $updatedText"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "This 3-level answer, table/flowchart & labelled diagram work completely offline. Optionally enhance with AI, synthesize from your own study PDF (e.g. Marrow/class notes), or mark as Completed & Verified.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = note.isVerified,
                    onClick = onToggleVerified,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(if (note.isVerified) "Completed & Verified" else "Mark Verified")
                    },
                    modifier = Modifier.testTag("smart_note_verify_chip")
                )

                OutlinedButton(
                    onClick = onUpdateNotes,
                    enabled = !isUpdating,
                    modifier = Modifier.testTag("smart_note_update_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Update,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isInbuiltFallback) "Enhance with AI (Optional)" else "Regenerate with AI (Optional)")
                }

                OutlinedButton(
                    onClick = onImportFromPdf,
                    enabled = !isUpdating,
                    modifier = Modifier.testTag("footer_import_pdf_note_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import from Study PDF (Optional)")
                }

                if (note.hasVerifiedBackup) {
                    TextButton(
                        onClick = onRestorePreviousVerified,
                        enabled = !isUpdating,
                        modifier = Modifier.testTag("smart_note_restore_verified_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restore Previous Verified")
                    }
                }
            }
        }
    }
}
