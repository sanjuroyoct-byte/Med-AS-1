package com.example.ui.notes

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.SmartExamNote
import com.example.domain.model.UiState
import com.example.ui.components.ComparisonTableCard
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FlowchartBlockCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.MedicalDiagramCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmStarRatingPill
import kotlinx.coroutines.launch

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
            val code = (state as? UiState.Success)?.data?.subject?.shortCode ?: "Smart Note"
            val chapterTitle = (state as? UiState.Success)?.data?.chapter?.title
            MedAsTopAppBar(
                title = "$code • Smart Exam Note",
                subtitle = chapterTitle,
                onNavigateBack = onNavigateBack,
                backTestTag = "smart_note_back_button",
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
                }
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
                        // Item 0: Question Header Card
                        item(key = "question_header") {
                            QuestionHeaderCard(
                                data = data,
                                activeNote = activeNote,
                                onToggleRevisionBook = viewModel::toggleRevisionBook,
                                onCreateFlashcard = viewModel::createFlashcard,
                                onAddToTodayStudyPlan = viewModel::addToTodayStudyPlan
                            )
                        }

                        // Item 1: Adaptive Marks Length Selector
                        item(key = "marks_selector") {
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
                                                Text(if (isCached) "${option.label} ✓" else option.label)
                                            },
                                            modifier = Modifier.testTag("marks_chip_${option.marks}")
                                        )
                                    }
                                }
                                Text(
                                    text = "${data.selectedMarks.label}: ${data.selectedMarks.formatLabel} • Question ID: ${data.parsedQuestion.questionId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Item 2: Visible Question & Subparts Preview before Generation / Regeneration
                        item(key = "question_generation_preview") {
                            QuestionGenerationPreviewCard(
                                data = data,
                                activeNote = activeNote,
                                onGenerateOrRegenerate = viewModel::generateSmartNote
                            )
                        }

                        if (data.isInspectingPdf) {
                            item(key = "banner_inspecting_pdf") {
                                NonBlockingBackgroundBanner(
                                    message = "Inspecting PDF pages locally (zero memory overload even for 500 MB notes)..."
                                )
                            }
                        }
                        if (data.isGeneratingNote) {
                            item(key = "banner_generating") {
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
                            item(key = "banner_notice") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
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
                            item(key = "banner_error") {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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

                        if (activeNote == null) {
                            item(key = "empty_note_actions") {
                                EmptyNoteCacheCard(
                                    data = data,
                                    onGenerate = viewModel::generateSmartNote,
                                    onImportPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                    onEnqueue = viewModel::addToPreparationQueue
                                )
                            }
                        } else {
                            item(key = "level_tabs") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        PrimaryTabRow(
                                            selectedTabIndex = data.selectedLevel.level - 1,
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.primary,
                                            indicator = {
                                                TabRowDefaults.SecondaryIndicator(
                                                    modifier = Modifier.tabIndicatorOffset(data.selectedLevel.level - 1),
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            },
                                            divider = {
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            }
                                        ) {
                                            ExplanationLevel.entries.forEach { level ->
                                                Tab(
                                                    selected = data.selectedLevel == level,
                                                    onClick = { viewModel.selectLevel(level) },
                                                    selectedContentColor = MaterialTheme.colorScheme.primary,
                                                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    text = {
                                                        Text(
                                                            text = when (level) {
                                                                ExplanationLevel.UNDERSTAND -> "Understand"
                                                                ExplanationLevel.LEARN -> "Learn"
                                                                ExplanationLevel.WRITE_IN_EXAM -> "Exam"
                                                            },
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = if (data.selectedLevel == level) FontWeight.SemiBold else FontWeight.Normal,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("level_tab_${level.level}")
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = data.selectedLevel.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (activeNote.diagrams.isNotEmpty()) {
                                val diagramsHeaderIndex = computeDiagramsHeaderIndex(data, activeNote)
                                item(key = "jump_to_diagrams") {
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

                            when (data.selectedLevel) {
                                ExplanationLevel.UNDERSTAND -> {
                                    item(key = "level_1_body") {
                                        LevelNarrativeCard(
                                            badge = "Level 1 • Simple English & Concept Intuition",
                                            body = activeNote.level1Understand
                                        )
                                    }
                                }

                                ExplanationLevel.LEARN -> {
                                    item(key = "level_2_body") {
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

                            activeNote.flowchart?.let { fc ->
                                if (fc.steps.isNotEmpty()) {
                                    item(key = "flowchart_block") {
                                        FlowchartBlockCard(flowchart = fc)
                                    }
                                }
                            }

                            items(activeNote.comparisonTables) { table ->
                                ComparisonTableCard(table = table)
                            }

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

                            if (activeNote.vivaPearls.isNotEmpty()) {
                                item(key = "viva_pearls") {
                                    VivaPearlsCard(pearls = activeNote.vivaPearls)
                                }
                            }

                            item(key = "note_footer") {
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

private fun computeDiagramsHeaderIndex(
    data: SmartNoteScreenData,
    activeNote: SmartExamNote
): Int {
    var count = 0
    count += 1 // question_header
    count += 1 // marks_selector
    count += 1 // question_generation_preview
    if (data.isInspectingPdf) count += 1
    if (data.isGeneratingNote) count += 1
    if (data.statusNotice != null) count += 1
    if (data.noteError != null && !data.isGeneratingNote) count += 1
    count += 1 // level_tabs
    if (activeNote.diagrams.isNotEmpty()) count += 1 // jump_to_diagrams
    count += when (data.selectedLevel) {
        ExplanationLevel.UNDERSTAND, ExplanationLevel.LEARN -> 1
        ExplanationLevel.WRITE_IN_EXAM -> activeNote.sections.size
    }
    if (activeNote.flowchart?.steps?.isNotEmpty() == true) count += 1
    count += activeNote.comparisonTables.size
    return count.coerceAtLeast(0)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionHeaderCard(
    data: SmartNoteScreenData,
    activeNote: SmartExamNote?,
    onToggleRevisionBook: () -> Unit,
    onCreateFlashcard: () -> Unit,
    onAddToTodayStudyPlan: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
                    val badgeText = when {
                        activeNote.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.OFFLINE_BLUEPRINT ->
                            "Subpart Blueprint"
                        activeNote.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.NEEDS_REGENERATION ||
                            activeNote.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.FLAGGED_MANUAL_REVIEW ||
                            activeNote.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.UNIDENTIFIED_QUESTION ->
                            activeNote.relevanceStatus.label
                        data.isInbuiltFallback -> "Verified Seed"
                        activeNote.generationStatus == NoteGenerationStatus.READY_COMPLETE ->
                            "Verified AI v${activeNote.contentVersion}"
                        else -> "Inbuilt Offline"
                    }
                    StatusBadge(
                        text = badgeText,
                        containerColor = if (activeNote.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.VERIFIED) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = if (activeNote.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.VERIFIED) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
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
                    onClick = onToggleRevisionBook,
                    leadingIcon = {
                        Icon(
                            imageVector = if (data.isInbuiltFallback && !data.isInRevisionBook) {
                                Icons.Filled.BookmarkAdd
                            } else if (data.isInRevisionBook) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Filled.BookmarkAdd
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(if (data.isInRevisionBook) "In Revision Book" else "Save to Revision Book")
                    },
                    modifier = Modifier.testTag("smart_note_revision_book_chip")
                )
                AssistChip(
                    onClick = onCreateFlashcard,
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
                    onClick = onAddToTodayStudyPlan,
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

@Composable
private fun EmptyNoteCacheCard(
    data: SmartNoteScreenData,
    onGenerate: () -> Unit,
    onImportPdf: () -> Unit,
    onEnqueue: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
                onClick = onGenerate,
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
                onClick = onImportPdf,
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
                onClick = onEnqueue,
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
