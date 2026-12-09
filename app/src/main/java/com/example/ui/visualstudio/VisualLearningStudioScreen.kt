package com.example.ui.visualstudio

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.visualstudio.VisualClinicalExample
import com.example.domain.visualstudio.VisualComparisonTable
import com.example.domain.visualstudio.VisualFlashcard
import com.example.domain.visualstudio.VisualRecallQuestion
import com.example.domain.visualstudio.VisualStudioProgress
import com.example.domain.visualstudio.VisualStudioTopicPackage
import com.example.domain.visualstudio.VisualSubjectTrack
import com.example.domain.visualstudio.VisualSyllabusTopicOption
import com.example.domain.visualstudio.VisualWorkflowStatus
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.theme.LocalMedAsColors

private enum class VisualStudioSectionTab(val shortTitle: String) {
    ALL("All 8"),
    EASY("1. Easy"),
    DIAGRAMS("2. Diagrams"),
    FLOWCHARTS("3. Flowcharts"),
    TABLES("4. Tables"),
    MEMORY("5. Memory"),
    CLINICAL("6. Clinical"),
    EXAM("7. Exam 2/5/10M"),
    RECALL("8. Recall")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualLearningStudioScreen(
    viewModel: VisualLearningStudioViewModel,
    onNavigateBack: () -> Unit,
    onOpenAdminVisualStudio: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showCustomTopicDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    val activePackage = state.activePackage

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = activePackage?.topicTitle ?: "Visual Learning Studio",
                subtitle = activePackage?.let { "${it.subjectName} • ${it.chapterTitle}" }
                    ?: "3rd MBBS • ENT, Ophthalmology, PSM & FMT",
                onNavigateBack = {
                    if (activePackage != null) {
                        viewModel.openPackage(null)
                    } else {
                        onNavigateBack()
                    }
                },
                actions = {
                    if (activePackage == null && onOpenAdminVisualStudio != null && state.adminAccess.isAdmin) {
                        IconButton(onClick = onOpenAdminVisualStudio) {
                            Icon(
                                Icons.Filled.AdminPanelSettings,
                                contentDescription = "Open Admin Visual Studio"
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.syncNow() }) {
                        Icon(Icons.Filled.Sync, contentDescription = "Sync Visual Studio")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (activePackage != null) {
                VisualTopicEightSectionView(
                    pkg = activePackage,
                    progress = state.progressByPackageId[activePackage.packageId],
                    isBusy = state.isBusy,
                    busyLabel = state.busyLabel,
                    onToggleFlashcardMastered = { cardId ->
                        viewModel.toggleFlashcardMastered(activePackage.packageId, cardId)
                    },
                    onToggleRecallDone = { qId ->
                        viewModel.toggleRecallQuestionDone(activePackage.packageId, qId)
                    },
                    onToggleTopicCompleted = {
                        viewModel.toggleTopicCompleted(activePackage.packageId)
                    },
                    modifier = Modifier
                        .widthIn(max = 880.dp)
                        .fillMaxSize()
                )
            } else {
                VisualStudioCatalogView(
                    state = state,
                    onSelectTrack = viewModel::selectTrack,
                    onSearchChange = viewModel::updateSearchQuery,
                    onOpenPackage = { viewModel.openPackage(it.packageId) },
                    onGenerateForSyllabusOption = viewModel::generateForSyllabusTopic,
                    onOpenCustomDialog = { showCustomTopicDialog = true },
                    modifier = Modifier
                        .widthIn(max = 880.dp)
                        .fillMaxSize()
                )
            }
        }
    }

    if (showCustomTopicDialog) {
        GenerateCustomVisualTopicDialog(
            initialTrack = state.selectedTrack ?: VisualSubjectTrack.ENT,
            onDismiss = { showCustomTopicDialog = false },
            onGenerate = { track, chapter, topic, question ->
                showCustomTopicDialog = false
                viewModel.generateCustomTopic(track, chapter, topic, question)
            }
        )
    }
}

@Composable
private fun VisualStudioCatalogView(
    state: VisualLearningStudioUiState,
    onSelectTrack: (VisualSubjectTrack?) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenPackage: (VisualStudioTopicPackage) -> Unit,
    onGenerateForSyllabusOption: (VisualSyllabusTopicOption) -> Unit,
    onOpenCustomDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    val visiblePackages = remember(state.allPackages, state.selectedTrack, state.searchQuery) {
        state.studentVisiblePackages()
    }
    val filteredSyllabus = remember(state.syllabusOptions, state.searchQuery) {
        state.filteredSyllabusOptions()
    }
    val existingIds = remember(state.allPackages) { state.allPackages.map { it.packageId }.toSet() }

    LazyColumn(
        modifier = modifier.testTag("visual_studio_catalog_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Editorial Intro Banner
        item {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "3rd MBBS Visual Mastery",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Every topic organized into 8 clean sections: Easy Explanation, Zoomable Diagrams, Flowcharts, Tables, Memory Booster, Clinical Cases, 2/5/10M Exam Answers & Active Recall.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Busy Generation Progress Banner
        if (state.isBusy) {
            item {
                MedAsSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.busyLabel.ifBlank { "Preparing visual topic..." },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Generating medically structured explanations, vector schematics, flowcharts, tables & flashcards.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Subject Track Selector (All 3rd MBBS / ENT / Ophthalmology / PSM / FMT)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedTrack == null,
                    onClick = { onSelectTrack(null) },
                    label = { Text("All 3rd MBBS") }
                )
                VisualSubjectTrack.entries.forEach { track ->
                    FilterChip(
                        selected = state.selectedTrack == track,
                        onClick = { onSelectTrack(track) },
                        label = { Text(track.shortLabel) }
                    )
                }
            }
        }

        // Search Field
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search ENT, Ophthalmology, PSM, FMT topics...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
            )
        }

        // Section Header: Ready Visual Topic Modules
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Visual Study Library (${visiblePackages.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any topic to open all 8 visual learning sections",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenCustomDialog,
                    enabled = !state.isBusy
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Custom Topic")
                }
            }
        }

        if (visiblePackages.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No visual modules match your filter yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Pick any syllabus topic below or tap Custom Topic to generate an 8-section visual module.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(visiblePackages, key = { it.packageId }) { pkg ->
                VisualTopicCatalogCard(
                    pkg = pkg,
                    progress = state.progressByPackageId[pkg.packageId],
                    accentColor = trackColor(pkg.subjectId, ext),
                    onClick = { onOpenPackage(pkg) }
                )
            }
        }

        // Syllabus Topic Picker for On-Demand Visual Generation
        item {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            val activeTrackLabel = (state.selectedTrack ?: VisualSubjectTrack.ENT).fullTitle
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Generate Visual Module from 3rd MBBS Syllabus",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Showing official syllabus topics for $activeTrackLabel. Select a subject chip above to switch.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (state.isLoadingSyllabus) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading 3rd MBBS syllabus topics...", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (filteredSyllabus.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No additional syllabus items matched this filter. Use 'Custom Topic' above to build a visual module for any exact 3rd MBBS chapter or university question.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredSyllabus.take(24), key = { it.topicKey }) { opt ->
                val alreadyBuilt = opt.topicKey in existingIds
                MedAsSurfaceCard(
                    modifier = Modifier.clickable(enabled = !state.isBusy) {
                        if (alreadyBuilt) {
                            state.allPackages.firstOrNull { it.packageId == opt.topicKey }?.let(onOpenPackage)
                        } else {
                            onGenerateForSyllabusOption(opt)
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = opt.chapterTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (opt.isHighYield) {
                                    Text(
                                        text = "• HIGH YIELD",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.chartAmber
                                    )
                                }
                            }
                            Text(
                                text = opt.topicTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        if (alreadyBuilt) {
                            OutlinedButton(
                                onClick = {
                                    state.allPackages.firstOrNull { it.packageId == opt.topicKey }?.let(onOpenPackage)
                                }
                            ) {
                                Text("Open")
                            }
                        } else {
                            Button(
                                onClick = { onGenerateForSyllabusOption(opt) },
                                enabled = !state.isBusy
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Build")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualTopicCatalogCard(
    pkg: VisualStudioTopicPackage,
    progress: VisualStudioProgress?,
    accentColor: Color,
    onClick: () -> Unit
) {
    val ext = LocalMedAsColors.current
    val totalCards = pkg.flashcards.size
    val masteredCards = progress?.masteredFlashcardIds?.size ?: 0
    val isPublishedAndVerified = pkg.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED && !pkg.hasUnverifiedDiagrams

    MedAsSurfaceCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("visual_topic_card_${pkg.packageId}"),
        borderColor = if (isPublishedAndVerified) {
            MaterialTheme.colorScheme.outlineVariant
        } else {
            ext.chartAmber.copy(alpha = 0.6f)
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = VisualSubjectTrack.entries.firstOrNull { it.subjectId == pkg.subjectId }?.shortLabel ?: pkg.subjectName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = pkg.chapterTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isPublishedAndVerified) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Filled.Verified,
                        contentDescription = "Verified",
                        tint = ext.chartTeal,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Verified",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.chartTeal
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = "Pending Admin Review",
                        tint = ext.chartAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Pending Review",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.chartAmber
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = pkg.topicTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = pkg.easyExplanationSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Compact Asset Counts + Progress
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${pkg.diagrams.size} Diagram • ${pkg.flowcharts.size} Flow • ${pkg.classificationTables.size} Table • $totalCards Cards",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (progress?.isTopicCompleted == true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = ext.chartTeal,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Studied",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.chartTeal,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (totalCards > 0 && masteredCards > 0) {
                Text(
                    text = "$masteredCards/$totalCards recalled",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun VisualTopicEightSectionView(
    pkg: VisualStudioTopicPackage,
    progress: VisualStudioProgress?,
    isBusy: Boolean,
    busyLabel: String,
    onToggleFlashcardMastered: (String) -> Unit,
    onToggleRecallDone: (String) -> Unit,
    onToggleTopicCompleted: () -> Unit,
    modifier: Modifier = Modifier,
    adminDiagramActions: (@Composable (String) -> Unit)? = null
) {
    val ext = LocalMedAsColors.current
    var selectedTabIndex by remember(pkg.packageId) { mutableIntStateOf(0) }
    val activeTab = VisualStudioSectionTab.entries[selectedTabIndex]
    var selectedMarksTab by remember(pkg.packageId) { mutableIntStateOf(10) }

    Column(modifier = modifier) {
        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 12.dp
        ) {
            VisualStudioSectionTab.entries.forEachIndexed { idx, tab ->
                Tab(
                    selected = selectedTabIndex == idx,
                    onClick = { selectedTabIndex = idx },
                    text = {
                        Text(
                            text = tab.shortTitle,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("visual_topic_detail_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isBusy) {
                item {
                    MedAsSurfaceCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(busyLabel.ifBlank { "Working..." }, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Topic Banner + Verification Governance Notice
            item {
                MedAsSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${pkg.subjectName} • ${pkg.chapterTitle}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (pkg.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED && !pkg.hasUnverifiedDiagrams) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = ext.chartTeal.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Verified, contentDescription = null, tint = ext.chartTeal, modifier = Modifier.size(13.dp))
                                    Text("Verified Module", style = MaterialTheme.typography.labelSmall, color = ext.chartTeal, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = ext.chartAmber.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = ext.chartAmber, modifier = Modifier.size(13.dp))
                                    Text("Admin Review Pending", style = MaterialTheme.typography.labelSmall, color = ext.chartAmber, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Text(
                        text = pkg.topicTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (pkg.linkedQuestionText.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "ASSIGNED SYLLABUS QUESTION",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = pkg.linkedQuestionText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (pkg.workflowStatus != VisualWorkflowStatus.APPROVED_PUBLISHED || pkg.hasUnverifiedDiagrams) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = ext.chartAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, ext.chartAmber.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = ext.chartAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "AI-assisted study draft: diagrams and labels are flagged for Administrator verification before being treated as authoritative. Cross-check with standard 3rd MBBS textbooks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // 1. EASY EXPLANATION
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.EASY) {
                item {
                    SectionHeadingBanner(
                        number = "1",
                        title = "Easy Explanation",
                        subtitle = "Simple, medically accurate English with difficult terms decoded",
                        accent = ext.chartNavy
                    )
                }
                item {
                    MedAsSurfaceCard {
                        Text(
                            text = pkg.easyExplanationSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (pkg.keyConcepts.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Core Takeaways",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            pkg.keyConcepts.forEachIndexed { idx, point ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = point,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        if (pkg.difficultTerms.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Difficult Medical Terms Explained Simply",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            pkg.difficultTerms.forEach { term ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = term.term,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = term.simpleMeaning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. VISUAL DIAGRAMS
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.DIAGRAMS) {
                item {
                    SectionHeadingBanner(
                        number = "2",
                        title = "Visual Diagrams",
                        subtitle = "Zoomable original labelled vector diagrams & verified figures",
                        accent = ext.chartTeal
                    )
                }
                if (pkg.diagrams.isEmpty()) {
                    item {
                        MedAsSurfaceCard {
                            Text(
                                text = "No diagram attached yet. An Administrator can upload a verified diagram for this topic.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(pkg.diagrams, key = { "diag_${it.id}" }) { diagram ->
                        ZoomableVisualDiagramCard(
                            diagram = diagram,
                            adminActions = adminDiagramActions?.let { block -> { block(diagram.id) } }
                        )
                    }
                }
            }

            // 3. FLOWCHARTS
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.FLOWCHARTS) {
                item {
                    SectionHeadingBanner(
                        number = "3",
                        title = "Flowcharts",
                        subtitle = "Step-by-step mechanisms, classifications & clinical pathways",
                        accent = ext.chartNavy
                    )
                }
                if (pkg.flowcharts.isEmpty()) {
                    item {
                        MedAsSurfaceCard {
                            Text(
                                text = "No flowchart available for this topic yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(pkg.flowcharts, key = { "flow_${it.id}" }) { fc ->
                        ZoomableSvgFlowchartCard(flowchart = fc)
                    }
                }
            }

            // 4. CLASSIFICATION TABLES
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.TABLES) {
                item {
                    SectionHeadingBanner(
                        number = "4",
                        title = "Classification & Comparison Tables",
                        subtitle = "High-yield structured comparisons ready for exam reproduction",
                        accent = ext.chartTeal
                    )
                }
                if (pkg.classificationTables.isEmpty()) {
                    item {
                        MedAsSurfaceCard {
                            Text(
                                text = "No classification tables added for this topic yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(pkg.classificationTables, key = { "tbl_${it.id}" }) { table ->
                        VisualComparisonTableCard(table = table)
                    }
                }
            }

            // 5. MEMORY BOOSTER
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.MEMORY) {
                item {
                    SectionHeadingBanner(
                        number = "5",
                        title = "Memory Booster",
                        subtitle = "Mnemonics, one-line memory hooks & examiner keywords",
                        accent = ext.chartAmber
                    )
                }
                item {
                    VisualMemoryBoosterSectionCard(pkg = pkg)
                }
            }

            // 6. CLINICAL CONNECTION
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.CLINICAL) {
                item {
                    SectionHeadingBanner(
                        number = "6",
                        title = "Clinical Connection",
                        subtitle = "Why this topic matters in OPD, wards, emergencies & viva",
                        accent = ext.chartNavy
                    )
                }
                item {
                    MedAsSurfaceCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.LocalHospital,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = pkg.clinicalSummary.ifBlank { "Clinical significance in 3rd MBBS postings." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                items(pkg.clinicalExamples, key = { "clin_${it.title}" }) { example ->
                    VisualClinicalExampleCard(example = example)
                }
            }

            // 7. EXAM ANSWER (2 / 5 / 10 MARKS)
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.EXAM) {
                item {
                    SectionHeadingBanner(
                        number = "7",
                        title = "University Exam Answers",
                        subtitle = "Exact 2-Mark, 5-Mark & 10-Mark structured scoring frameworks",
                        accent = ext.chartTeal
                    )
                }
                item {
                    MedAsSurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(2 to "2 Marks", 5 to "5 Marks", 10 to "10 Marks").forEach { (marks, label) ->
                                FilterChip(
                                    selected = selectedMarksTab == marks,
                                    onClick = { selectedMarksTab = marks },
                                    label = { Text(label, fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        val rawAnswer = when (selectedMarksTab) {
                            2 -> pkg.examAnswers.twoMarkAnswer
                            5 -> pkg.examAnswers.fiveMarkAnswer
                            else -> pkg.examAnswers.tenMarkAnswer
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = formatVisualRichText(rawAnswer),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (pkg.examAnswers.examinerTip.isNotBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = ext.chartTeal.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, ext.chartTeal.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Filled.Lightbulb,
                                        contentDescription = null,
                                        tint = ext.chartTeal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Examiner Scoring Tip",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.chartTeal
                                        )
                                        Text(
                                            text = pkg.examAnswers.examinerTip,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 8. ACTIVE RECALL (Flashcards + Short Q&A)
            if (activeTab == VisualStudioSectionTab.ALL || activeTab == VisualStudioSectionTab.RECALL) {
                item {
                    SectionHeadingBanner(
                        number = "8",
                        title = "Active Recall",
                        subtitle = "Tap-to-flip flashcards & rapid self-test viva questions",
                        accent = ext.chartAmber
                    )
                }
                item {
                    VisualActiveRecallSection(
                        pkg = pkg,
                        progress = progress,
                        onToggleFlashcardMastered = onToggleFlashcardMastered,
                        onToggleRecallDone = onToggleRecallDone,
                        onToggleTopicCompleted = onToggleTopicCompleted
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeadingBanner(
    number: String,
    title: String,
    subtitle: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VisualComparisonTableCard(table: VisualComparisonTable) {
    val ext = LocalMedAsColors.current
    val scrollState = rememberScrollState()

    MedAsSurfaceCard {
        Text(
            text = table.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (table.subtitle.isNotBlank()) {
            Text(
                text = table.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (table.headers.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState)
                ) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    ) {
                        table.headers.forEachIndexed { idx, header ->
                            Text(
                                text = header,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .width(if (idx == 0) 136.dp else 156.dp)
                                    .padding(horizontal = 6.dp)
                            )
                        }
                    }

                    // Body rows
                    table.rows.forEachIndexed { rowIdx, row ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .background(
                                    if (rowIdx % 2 == 1) {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                        ) {
                            table.headers.indices.forEach { colIdx ->
                                val cellText = row.getOrNull(colIdx).orEmpty()
                                Text(
                                    text = cellText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (colIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .width(if (colIdx == 0) 136.dp else 156.dp)
                                        .padding(horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (table.takeawayNote.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.chartTeal.copy(alpha = 0.10f)
            ) {
                Text(
                    text = "Key Takeaway: ${table.takeawayNote}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualMemoryBoosterSectionCard(pkg: VisualStudioTopicPackage) {
    val ext = LocalMedAsColors.current
    val memory = pkg.memoryBooster

    MedAsSurfaceCard {
        if (memory.mnemonics.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Filled.Psychology,
                    contentDescription = null,
                    tint = ext.chartAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "High-Yield Mnemonics",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            memory.mnemonics.forEach { item ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ext.chartAmber.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, ext.chartAmber.copy(alpha = 0.32f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (item.title.isNotBlank()) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.chartAmber
                            )
                        }
                        Text(
                            text = item.code,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.expansion,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (memory.memoryHooks.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "One-Line Memory Hooks",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            memory.memoryHooks.forEach { hook ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.chartAmber
                    )
                    Text(
                        text = hook,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (memory.examKeywords.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "Must-Write Examiner Keywords",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                memory.examKeywords.forEach { keyword ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = keyword,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualClinicalExampleCard(example: VisualClinicalExample) {
    val ext = LocalMedAsColors.current
    MedAsSurfaceCard {
        Text(
            text = example.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = example.vignette,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "BEDSIDE CLUE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.chartAmber
                    )
                    Text(
                        text = example.bedsideClue,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.small,
                color = ext.chartTeal.copy(alpha = 0.12f)
            ) {
                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "ACTION",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.chartTeal
                    )
                    Text(
                        text = example.clinicalAction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun VisualActiveRecallSection(
    pkg: VisualStudioTopicPackage,
    progress: VisualStudioProgress?,
    onToggleFlashcardMastered: (String) -> Unit,
    onToggleRecallDone: (String) -> Unit,
    onToggleTopicCompleted: () -> Unit
) {
    val ext = LocalMedAsColors.current
    val flippedCards = remember(pkg.packageId) { mutableStateMapOf<String, Boolean>() }
    val revealedQuestions = remember(pkg.packageId) { mutableStateMapOf<String, Boolean>() }

    val totalItems = pkg.flashcards.size + pkg.recallQuestions.size
    val doneItems = (progress?.masteredFlashcardIds?.size ?: 0) + (progress?.completedRecallQuestionIds?.size ?: 0)
    val masteryFraction = if (totalItems > 0) (doneItems.toFloat() / totalItems).coerceIn(0f, 1f) else 0f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Mastery Progress Bar + Complete Toggle
        MedAsSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Active Recall Mastery",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$doneItems of $totalItems recall items mastered",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onToggleTopicCompleted) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (progress?.isTopicCompleted == true) ext.chartTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (progress?.isTopicCompleted == true) "Topic Studied" else "Mark Studied")
                }
            }
            LinearProgressIndicator(
                progress = { masteryFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            )
        }

        // Interactive Flashcards
        if (pkg.flashcards.isNotEmpty()) {
            Text(
                text = "Tap-to-Flip Flashcards (${pkg.flashcards.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            pkg.flashcards.forEach { card: VisualFlashcard ->
                val isFlipped = flippedCards[card.id] == true
                val isMastered = progress?.masteredFlashcardIds?.contains(card.id) == true
                MedAsSurfaceCard(
                    modifier = Modifier.clickable { flippedCards[card.id] = !isFlipped },
                    containerColor = if (isFlipped) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    borderColor = if (isMastered) ext.chartTeal.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFlipped) "ANSWER • TAP TO FLIP BACK" else "FLASHCARD • TAP TO REVEAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isFlipped) ext.chartTeal else MaterialTheme.colorScheme.primary
                        )
                        if (card.tag.isNotBlank()) {
                            Text(
                                text = card.tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = if (isFlipped) card.back else card.front,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isFlipped) FontWeight.Normal else FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { onToggleFlashcardMastered(card.id) }) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (isMastered) ext.chartTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isMastered) "Mastered" else "Mark Mastered")
                        }
                    }
                }
            }
        }

        // Short Self-Test Recall Questions
        if (pkg.recallQuestions.isNotEmpty()) {
            Text(
                text = "Rapid Viva & Recall Self-Test (${pkg.recallQuestions.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            pkg.recallQuestions.forEachIndexed { idx, rq: VisualRecallQuestion ->
                val isRevealed = revealedQuestions[rq.id] == true
                val isDone = progress?.completedRecallQuestionIds?.contains(rq.id) == true
                MedAsSurfaceCard(
                    borderColor = if (isDone) ext.chartTeal.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Quiz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Q${idx + 1}. ${rq.question}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isRevealed) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = ext.chartTeal.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = rq.answer,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { revealedQuestions[rq.id] = !isRevealed }) {
                            Text(if (isRevealed) "Hide Answer" else "Reveal Answer")
                        }
                        TextButton(onClick = { onToggleRecallDone(rq.id) }) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (isDone) ext.chartTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isDone) "Got It" else "Mark Practiced")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GenerateCustomVisualTopicDialog(
    initialTrack: VisualSubjectTrack,
    onDismiss: () -> Unit,
    onGenerate: (VisualSubjectTrack, String, String, String) -> Unit
) {
    var selectedTrack by remember { mutableStateOf(initialTrack) }
    var chapterTitle by remember { mutableStateOf("") }
    var topicTitle by remember { mutableStateOf("") }
    var exactQuestion by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Build Visual Learning Module")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Select 3rd MBBS subject and enter the exact syllabus topic. All 8 visual sections will be created strictly for this topic.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VisualSubjectTrack.entries.forEach { track ->
                        FilterChip(
                            selected = selectedTrack == track,
                            onClick = { selectedTrack = track },
                            label = { Text(track.shortLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = chapterTitle,
                    onValueChange = { chapterTitle = it },
                    label = { Text("Chapter (e.g., Middle Ear / Glaucoma)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topicTitle,
                    onValueChange = { topicTitle = it },
                    label = { Text("Exact Syllabus Topic *") },
                    placeholder = { Text("e.g., Secretory Otitis Media") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = exactQuestion,
                    onValueChange = { exactQuestion = it },
                    label = { Text("Exact University Question (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(selectedTrack, chapterTitle, topicTitle, exactQuestion) },
                enabled = topicTitle.isNotBlank()
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Generate 8 Sections")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun trackColor(subjectId: String, ext: com.example.ui.theme.MedAsExtendedColors): Color =
    when (subjectId) {
        VisualSubjectTrack.ENT.subjectId -> ext.chartNavy
        VisualSubjectTrack.OPHTHALMOLOGY.subjectId -> ext.chartTeal
        VisualSubjectTrack.PSM.subjectId -> ext.chartAmber
        VisualSubjectTrack.FMT.subjectId -> ext.chartNavy
        else -> ext.chartNavy
    }

/**
 * Cleanly formats markdown **bold** segments inside 2/5/10-mark exam answers into crisp AnnotatedString.
 */
internal fun formatVisualRichText(raw: String): AnnotatedString = buildAnnotatedString {
    val cleaned = raw.trim()
    val regex = Regex("\\*\\*(.+?)\\*\\*")
    var cursor = 0
    for (match in regex.findAll(cleaned)) {
        if (match.range.first > cursor) {
            append(cleaned.substring(cursor, match.range.first))
        }
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(match.groupValues[1])
        }
        cursor = match.range.last + 1
    }
    if (cursor < cleaned.length) {
        append(cleaned.substring(cursor))
    }
}
