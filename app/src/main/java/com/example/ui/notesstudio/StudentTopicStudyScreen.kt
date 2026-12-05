package com.example.ui.notesstudio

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.AiFlashcardCategory
import com.example.domain.model.FlashcardRecallAction
import com.example.domain.model.StudentTopicMaterialProgress
import com.example.domain.model.StudioFlashcard
import com.example.domain.model.StudyMaterialPackage
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import java.io.File

@Composable
fun StudentTopicStudyScreen(
    viewModel: StudentTopicStudyViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }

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
                title = state.topicHeaderTitle,
                subtitle = state.selectedPackage?.let { "${it.subjectName} • Faculty-Approved Study Pack" }
                    ?: "Authorized Published Materials Only",
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (state.publishedPackages.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MedAsSurfaceCard {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                    Text("No Approved Study Material Published Yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Only Administrator-reviewed and published MBBS exam notes and instant flashcards appear here. Unpublished drafts remain strictly hidden until faculty approval.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Scaffold
        }

        val pkg = state.selectedPackage ?: state.publishedPackages.first()
        val progress = state.progressByPackageId[pkg.packageId]

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.publishedPackages.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.publishedPackages.forEach { item ->
                        FilterChip(
                            selected = item.packageId == pkg.packageId,
                            onClick = { viewModel.selectPackage(item.packageId) },
                            label = { Text("${item.subjectName}: ${item.topicTitle}") }
                        )
                    }
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Structured Notes") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Mark-Wise Answers") })
                Tab(selected = selectedTab == 2, onClick = {
                    selectedTab = 2
                    viewModel.markOriginalNotesViewed(pkg.packageId)
                }, text = { Text("Original Notes (${pkg.pages.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Flashcards (${state.flashcards.size})") })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Active Recall") })
            }

            when (selectedTab) {
                0 -> StudentStructuredNotesTab(
                    pkg = pkg,
                    progress = progress,
                    onMarkRevised = { viewModel.markNotesRevised(pkg.packageId) }
                )

                1 -> StudentMarkWiseAnswersTab(pkg = pkg)

                2 -> StudentOriginalNotesTab(pkg = pkg)

                3 -> StudentFlashcardsDeckTab(
                    state = state,
                    onSelectCategory = viewModel::setCategoryFilter,
                    onToggleDifficultOnly = viewModel::toggleDifficultOnly,
                    onShuffle = viewModel::shuffleFlashcards,
                    onResetDeck = viewModel::resetDeckOrder,
                    onRecallAction = viewModel::recordFlashcardRecall
                )

                4 -> StudentActiveRecallTab(
                    pkg = pkg,
                    progress = progress,
                    onLogRecallCheck = { viewModel.markRecallAnswered(pkg.packageId) }
                )
            }
        }
    }
}

@Composable
private fun StudentStructuredNotesTab(
    pkg: StudyMaterialPackage,
    progress: StudentTopicMaterialProgress?,
    onMarkRevised: () -> Unit
) {
    val notes = pkg.examNotes
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f),
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text("Admin-Approved MBBS Structured Notes • v${pkg.versionNumber}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    "${pkg.mbbsYearLabel} • ${pkg.subjectName} • ${pkg.chapterTitle} • ${pkg.topicTitle}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (!notes?.topicSummary.isNullOrBlank()) {
                    Text(notes!!.topicSummary, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    notes?.sourceFidelityStatement.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Revisions logged: ${progress?.revisionCount ?: 0}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(onClick = onMarkRevised) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mark Revision Done")
                    }
                }
            }
        }

        if (notes != null) {
            items(notes.sections) { sec ->
                MedAsSurfaceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(sec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (sec.sourcePageRefs.isNotEmpty()) {
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                                Text(
                                    "Source p.${sec.sourcePageRefs.joinToString(",")}",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                    if (sec.uploadedSourcePoints.isNotEmpty()) {
                        Text("FROM UPLOADED NOTES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        sec.uploadedSourcePoints.forEach { pt ->
                            Text("• $pt", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (sec.supplementaryAiExplanations.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("SUPPLEMENTARY AI EXPLANATION", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                        sec.supplementaryAiExplanations.forEach { pt ->
                            Text("◦ $pt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (sec.clinicalCorrelation.isNotBlank()) {
                        Text("Clinical Correlation: ${sec.clinicalCorrelation}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (notes.importantDiagrams.isNotEmpty()) {
                item {
                    MedAsSurfaceCard {
                        Text("Important Diagrams & Labels", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        notes.importantDiagrams.forEach { d ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("${d.diagramTitle} (Page ${d.pageNumber})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            if (d.labels.isNotEmpty()) {
                                Text("Key Labels: ${d.labels.joinToString(" • ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (d.explanation.isNotBlank()) {
                                Text(d.explanation, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            if (notes.importantTables.isNotEmpty()) {
                item {
                    MedAsSurfaceCard {
                        Text("Important Comparison & Classification Tables", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        notes.importantTables.forEach { tbl ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("${tbl.title} (Page ${tbl.pageNumber})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            if (tbl.headers.isNotEmpty()) {
                                Text(tbl.headers.joinToString("  |  "), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            tbl.rows.forEach { row ->
                                Text(row.joinToString("  |  "), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentMarkWiseAnswersTab(pkg: StudyMaterialPackage) {
    val answers = pkg.examNotes?.markWiseAnswers.orEmpty().sortedBy { it.marks }
    var selectedMarks by remember(pkg.packageId, answers) {
        mutableIntStateOf(answers.firstOrNull()?.marks ?: 5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                answers.forEach { ans ->
                    FilterChip(
                        selected = ans.marks == selectedMarks,
                        onClick = { selectedMarks = ans.marks },
                        label = { Text("${ans.marks} Marks Pattern") }
                    )
                }
            }
        }

        val active = answers.firstOrNull { it.marks == selectedMarks } ?: answers.firstOrNull()
        if (active == null) {
            item {
                MedAsSurfaceCard { Text("No mark-wise answers generated for this topic.", style = MaterialTheme.typography.bodySmall) }
            }
        } else {
            item {
                MedAsSurfaceCard {
                    Text("${active.marks}-Mark University Examination Answer", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(active.questionPrompt, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(active.openingStatement, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    if (active.uploadedSourcePoints.isNotEmpty()) {
                        Text("CORE POINTS (FROM UPLOADED NOTES):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        active.uploadedSourcePoints.forEach { pt ->
                            Text("• $pt", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (active.supplementaryExamPoints.isNotEmpty()) {
                        Text("SUPPLEMENTARY EXAM COMPLETENESS POINTS:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                        active.supplementaryExamPoints.forEach { pt ->
                            Text("◦ $pt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (active.diagramOrTableHint.isNotBlank()) {
                        Text("Draw in Exam: ${active.diagramOrTableHint}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (active.keyTermsToUnderline.isNotEmpty()) {
                        Text("Underline Keywords: ${active.keyTermsToUnderline.joinToString(" • ")}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentOriginalNotesTab(pkg: StudyMaterialPackage) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MedAsSurfaceCard {
                Text("Original Uploaded Note Pages (${pkg.pages.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Preserved in exact original upload order for complete academic traceability.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(pkg.pages, key = { it.pageId }) { page ->
            MedAsSurfaceCard {
                Text("Page ${page.pageOrder}: ${page.fileName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Type: ${page.mimeType} • SHA-256: ${page.sha256Checksum.take(12)}...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val file = File(page.localFilePath)
                if (page.mimeType.startsWith("image/") && file.exists()) {
                    AsyncImage(
                        model = file,
                        contentDescription = "Original Note Page ${page.pageOrder}",
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentScale = ContentScale.Fit
                    )
                } else if (page.downloadUrl.isNotBlank() && page.mimeType.startsWith("image/")) {
                    AsyncImage(
                        model = page.downloadUrl,
                        contentDescription = "Original Note Page ${page.pageOrder}",
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }

        pkg.ocrExtraction?.let { ocr ->
            item {
                MedAsSurfaceCard {
                    Text("Admin-Verified OCR Transcription", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(ocr.extractedFullText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun StudentFlashcardsDeckTab(
    state: StudentTopicStudyUiState,
    onSelectCategory: (AiFlashcardCategory?) -> Unit,
    onToggleDifficultOnly: (Boolean) -> Unit,
    onShuffle: () -> Unit,
    onResetDeck: () -> Unit,
    onRecallAction: (String, FlashcardRecallAction) -> Unit
) {
    var currentIndex by remember(state.flashcards.map { it.cardId }) { mutableIntStateOf(0) }
    var answerRevealed by remember(currentIndex, state.flashcards.map { it.cardId }) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = state.selectedCategoryFilter == null && !state.difficultOnlyFilter,
                    onClick = {
                        onSelectCategory(null)
                        onToggleDifficultOnly(false)
                    },
                    label = { Text("All (${state.flashcards.size})") }
                )
                FilterChip(
                    selected = state.difficultOnlyFilter,
                    onClick = { onToggleDifficultOnly(!state.difficultOnlyFilter) },
                    label = { Text("Difficult / Retry") }
                )
                AiFlashcardCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = state.selectedCategoryFilter == cat,
                        onClick = { onSelectCategory(if (state.selectedCategoryFilter == cat) null else cat) },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    onShuffle()
                    currentIndex = 0
                    answerRevealed = false
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Shuffle")
                }
                OutlinedButton(onClick = {
                    onResetDeck()
                    currentIndex = 0
                    answerRevealed = false
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry Deck")
                }
            }
        }

        val cards = state.flashcards
        if (cards.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text("No flashcards match the current filter.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            val safeIndex = currentIndex.coerceIn(0, cards.lastIndex)
            val card = cards[safeIndex]
            item {
                MedAsSurfaceCard(
                    borderColor = if (card.isDifficult) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Card ${safeIndex + 1} of ${cards.size} • ${card.category.label}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (card.isDifficult) {
                            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                                Text(
                                    "High Priority (Lapses: ${card.lapseCount})",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    Text(
                        if (card.isAiSupplementary) "AI Supplementary Practice" else "From Uploaded Notes${card.sourcePageRef?.let { " • Page $it" } ?: ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )

                    Spacer(Modifier.height(6.dp))
                    Text(card.frontQuestion, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))

                    if (!answerRevealed) {
                        Button(onClick = { answerRevealed = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reveal Answer")
                        }
                    } else {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(card.backAnswer, style = MaterialTheme.typography.bodyMedium)
                        if (card.uploadedSourceBasis.isNotBlank()) {
                            Text("Source basis: ${card.uploadedSourceBasis}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onRecallAction(card.cardId, FlashcardRecallAction.DONT_KNOW)
                                    answerRevealed = false
                                    currentIndex = (safeIndex + 1) % cards.size
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Don't Know")
                            }
                            Button(
                                onClick = {
                                    onRecallAction(card.cardId, FlashcardRecallAction.KNOW)
                                    answerRevealed = false
                                    currentIndex = (safeIndex + 1) % cards.size
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Know")
                            }
                        }
                    }
                    Text(
                        "Spaced Repetition: Streak ${card.repetitions} • Interval ${card.intervalDays}d • Ease ${"%.2f".format(card.easeFactor)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StudentActiveRecallTab(
    pkg: StudyMaterialPackage,
    progress: StudentTopicMaterialProgress?,
    onLogRecallCheck: () -> Unit
) {
    val prompts = pkg.examNotes?.activeRecallQuestions.orEmpty()
    val revealedMap = remember(pkg.packageId) { mutableStateMapOf<String, Boolean>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MedAsSurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Active Recall Practice (${prompts.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Recall checks completed: ${progress?.recallQuestionsAnswered ?: 0} • Flashcards reviewed: ${progress?.flashcardsReviewedCount ?: 0}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        items(prompts, key = { it.id }) { q ->
            val isShown = revealedMap[q.id] == true
            MedAsSurfaceCard {
                Text(q.question, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                q.sourcePageRef?.let { p ->
                    Text("Traced to Uploaded Note Page $p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                if (!isShown) {
                    OutlinedButton(onClick = {
                        revealedMap[q.id] = true
                        onLogRecallCheck()
                    }) { Text("Check Expected Key Points") }
                } else {
                    q.expectedKeyPoints.forEach { pt ->
                        Text("• $pt", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
