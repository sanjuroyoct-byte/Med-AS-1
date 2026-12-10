package com.example.ui.checklist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.checklist.ChecklistSyncStatus
import com.example.domain.checklist.ChecklistPriority
import com.example.domain.checklist.ChecklistQuestionItem
import com.example.domain.checklist.ChecklistQuestionType
import com.example.domain.checklist.ChecklistSubject
import com.example.domain.checklist.ChecklistSubtopic
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.theme.LocalMedAsColors

@Composable
fun QuestionChecklistScreen(
    viewModel: QuestionChecklistViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = LocalMedAsColors.current
    val primaryAccent = MaterialTheme.colorScheme.primary

    val subjectAccents = mapOf(
        "ent_ear" to primaryAccent,
        "psm" to ext.chartTeal,
        "ophthalmology" to ext.chartAmber,
        "fmt" to MaterialTheme.colorScheme.tertiary
    )

    val filteredSubtopicsBySubject = state.visibleSubjects.map { subject ->
        val filteredSubtopics = subject.subtopics.mapNotNull { subtopic ->
            val matchingQuestions = QuestionChecklistAnalytics.filterQuestions(
                questions = subtopic.questions,
                completedIds = state.completedIds,
                filter = state.activeFilter,
                query = state.searchQuery
            )
            if (matchingQuestions.isEmpty()) null else subtopic to matchingQuestions
        }
        subject to filteredSubtopics
    }
    val totalMatchingQuestions = filteredSubtopicsBySubject.sumOf { (_, subs) ->
        subs.sumOf { it.second.size }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MedAsTopAppBar(
                title = "Question Preparation Checklist",
                subtitle = "TIMES MEDICO • ENT, PSM, Ophthalmology & FMT",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = { viewModel.syncNow() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("checklist_sync_button")
                    ) {
                        Icon(
                            imageVector = when (state.syncStatus) {
                                ChecklistSyncStatus.SYNCED -> Icons.Filled.CloudDone
                                ChecklistSyncStatus.OFFLINE_SAVED -> Icons.Filled.CloudOff
                                else -> Icons.Filled.Sync
                            },
                            contentDescription = "Sync checklist progress with Firebase",
                            tint = when (state.syncStatus) {
                                ChecklistSyncStatus.SYNCED -> ext.chartTeal
                                ChecklistSyncStatus.OFFLINE_SAVED -> ext.chartAmber
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 880.dp)
                    .fillMaxSize()
                    .testTag("question_checklist_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Overall Progress Card
                item(key = "overall_progress") {
                    OverallProgressHeroCard(
                        stats = state.overallStats,
                        syncStatus = state.syncStatus,
                        autoSyncNotice = state.autoSyncNotice,
                        onSyncNow = { viewModel.syncNow() }
                    )
                }

                // 2. Subject-wise Progress Bars (2x2 Grid — Tap to filter subject)
                item(key = "subject_progress_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Subject-wise Preparation",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (state.selectedSubjectId != null) {
                                TextButton(onClick = { viewModel.selectSubject(null) }) {
                                    Text("Show All 4 Subjects")
                                }
                            } else {
                                Text(
                                    text = "Tap a subject to filter",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val rows = state.subjects.chunked(2)
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { subject ->
                                    val accent = subjectAccents[subject.id] ?: MaterialTheme.colorScheme.primary
                                    val stats = state.statsForSubject(subject)
                                    val isSelected = state.selectedSubjectId == subject.id
                                    SubjectProgressTile(
                                        subject = subject,
                                        stats = stats,
                                        accentColor = accent,
                                        selected = isSelected,
                                        onClick = { viewModel.selectSubject(subject.id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 3. Filters, Search & Priority Key
                item(key = "filters_and_search") {
                    MedAsSurfaceCard(contentPadding = 14.dp) {
                        // Filter Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChecklistFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    ChecklistFilter.ALL -> state.totalInScope
                                    ChecklistFilter.PENDING -> state.pendingInScope
                                    ChecklistFilter.COMPLETED -> state.completedInScope
                                    ChecklistFilter.HIGH_PRIORITY -> state.highPriorityInScope
                                }
                                val selected = state.activeFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectFilter(filter) },
                                    label = {
                                        Text(
                                            text = "${filter.label} ($count)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("checklist_filter_${filter.name.lowercase()}")
                                )
                            }
                        }

                        // Search Bar
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = { viewModel.updateSearchQuery(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checklist_search_field"),
                            placeholder = {
                                Text(
                                    text = "Search any topic, question, LAQ, SAQ, VSAQ...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Search questions",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (state.searchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear search"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            )
                        )

                        // Priority Key & Expand/Collapse Controls
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Key: [5] Most repeated  •  [3] Less common  •  [1] Has scope  •  [-] Minor topic (read fully)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Showing $totalMatchingQuestions questions",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = { viewModel.expandAllVisible() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Expand All", style = MaterialTheme.typography.labelMedium)
                                    }
                                    TextButton(
                                        onClick = { viewModel.collapseAllVisible() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Collapse All", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Empty Filtered State
                if (totalMatchingQuestions == 0) {
                    item(key = "empty_filter_state") {
                        MedAsSurfaceCard(contentPadding = 24.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = ext.chartTeal,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = when (state.activeFilter) {
                                        ChecklistFilter.COMPLETED -> "No completed questions here yet"
                                        ChecklistFilter.PENDING -> "All matching questions are completed!"
                                        else -> "No questions match your current filter"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tick any question checkbox after preparing it, or untick anytime to revise again.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        viewModel.selectFilter(ChecklistFilter.ALL)
                                        viewModel.updateSearchQuery("")
                                    }
                                ) {
                                    Text("Reset Filters")
                                }
                            }
                        }
                    }
                } else {
                    // 5. Subject -> Subtopic -> LAQ / SAQ / VSAQ -> Individual Question Rows
                    filteredSubtopicsBySubject.forEach { (subject, subtopicPairs) ->
                        if (subtopicPairs.isEmpty()) return@forEach
                        val accent = subjectAccents[subject.id] ?: primaryAccent
                        val subjectStats = state.statsForSubject(subject)

                        item(key = "subject_header_${subject.id}") {
                            SubjectSectionHeader(
                                subject = subject,
                                stats = subjectStats,
                                accentColor = accent
                            )
                        }

                        subtopicPairs.forEach { (subtopic, visibleQuestions) ->
                            val subtopicStats = state.statsForSubtopic(subtopic.questions)
                            val isExpanded = state.searchQuery.isNotBlank() ||
                                (subtopic.id in state.expandedSubtopicIds)

                            item(key = "subtopic_${subtopic.id}") {
                                SubtopicChecklistCard(
                                    subtopic = subtopic,
                                    visibleQuestions = visibleQuestions,
                                    completedIds = state.completedIds,
                                    stats = subtopicStats,
                                    accentColor = accent,
                                    expanded = isExpanded,
                                    onToggleExpanded = { viewModel.toggleSubtopicExpanded(subtopic.id) },
                                    onToggleQuestion = { qId, checked ->
                                        viewModel.toggleQuestion(qId, checked)
                                    }
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun OverallProgressHeroCard(
    stats: ChecklistProgressStats,
    syncStatus: ChecklistSyncStatus,
    autoSyncNotice: String?,
    onSyncNow: () -> Unit
) {
    val ext = LocalMedAsColors.current
    val primary = MaterialTheme.colorScheme.primary

    MedAsSurfaceCard(
        borderColor = primary.copy(alpha = 0.35f),
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "OVERALL PREPARATION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
                Text(
                    text = "${stats.completed} / ${stats.total} Questions Completed",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${stats.pending} pending for revision • Tap any question to tick or untick",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (stats.percent == 100) ext.chartTeal.copy(alpha = 0.14f) else primary.copy(alpha = 0.12f)
            ) {
                Text(
                    text = "${stats.percent}%",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (stats.percent == 100) ext.chartTeal else primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        LinearProgressIndicator(
            progress = { stats.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape),
            color = if (stats.percent == 100) ext.chartTeal else primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSyncNow),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val (icon, tint, label) = when (syncStatus) {
                ChecklistSyncStatus.SYNCED -> Triple(
                    Icons.Filled.CloudDone,
                    ext.chartTeal,
                    "Saved to your Firebase account — preserved across logout & devices"
                )
                ChecklistSyncStatus.SYNCING -> Triple(
                    Icons.Filled.Sync,
                    primary,
                    "Syncing checklist progress with Firebase..."
                )
                ChecklistSyncStatus.OFFLINE_SAVED -> Triple(
                    Icons.Filled.CloudOff,
                    ext.chartAmber,
                    "Saved on device — will sync to Firebase automatically when online"
                )
                ChecklistSyncStatus.IDLE -> Triple(
                    Icons.Filled.CloudDone,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    "Linked to your Firebase account"
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!autoSyncNotice.isNullOrBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = ext.chartTeal.copy(alpha = 0.12f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = ext.chartTeal,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = autoSyncNotice,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.chartTeal
                    )
                }
            }
        }
    }
}

@Composable
private fun SubjectProgressTile(
    subject: ChecklistSubject,
    stats: ChecklistProgressStats,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = if (selected) {
        accentColor.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (selected) {
        BorderStroke(1.5.dp, accentColor)
    } else {
        BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Card(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("checklist_subject_tile_${subject.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = container),
        border = border,
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 1.dp else 0.5.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subject.shortTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${stats.percent}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }

            LinearProgressIndicator(
                progress = { stats.fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )

            Text(
                text = "${stats.completed} / ${stats.total} completed",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SubjectSectionHeader(
    subject: ChecklistSubject,
    stats: ChecklistProgressStats,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 22.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = subject.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = accentColor.copy(alpha = 0.12f)
        ) {
            Text(
                text = "${stats.completed}/${stats.total} • ${stats.percent}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun SubtopicChecklistCard(
    subtopic: ChecklistSubtopic,
    visibleQuestions: List<ChecklistQuestionItem>,
    completedIds: Set<String>,
    stats: ChecklistProgressStats,
    accentColor: Color,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleQuestion: (questionId: String, completed: Boolean) -> Unit
) {
    val ext = LocalMedAsColors.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("checklist_subtopic_${subtopic.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtopic Header (clickable to expand/collapse)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = subtopic.code,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = subtopic.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${stats.completed} / ${stats.total} completed (${stats.percent}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (stats.percent == 100) ext.chartTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse subtopic" else "Expand subtopic",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LinearProgressIndicator(
                    progress = { stats.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = if (stats.percent == 100) ext.chartTeal else accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    if (!subtopic.note.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = subtopic.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Preserve exact LAQ -> SAQ -> VSAQ ordering
                    val orderedTypes = listOf(
                        ChecklistQuestionType.LAQ,
                        ChecklistQuestionType.SAQ,
                        ChecklistQuestionType.VSAQ
                    )
                    orderedTypes.forEach { qType ->
                        val itemsForType = visibleQuestions.filter { it.type == qType }
                        if (itemsForType.isEmpty()) return@forEach

                        QuestionTypeGroupHeader(
                            type = qType,
                            completedCount = itemsForType.count { it.id in completedIds },
                            totalCount = itemsForType.size
                        )

                        itemsForType.forEachIndexed { idx, question ->
                            val isChecked = question.id in completedIds
                            QuestionChecklistRow(
                                question = question,
                                checked = isChecked,
                                onCheckedChange = { next ->
                                    onToggleQuestion(question.id, next)
                                }
                            )
                            if (idx < itemsForType.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 52.dp, end = 14.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun QuestionTypeGroupHeader(
    type: ChecklistQuestionType,
    completedCount: Int,
    totalCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${type.code}  •  ${type.fullLabel}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "$completedCount/$totalCount",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuestionChecklistRow(
    question: ChecklistQuestionItem,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val ext = LocalMedAsColors.current
    val (badgeBg, badgeFg) = when (question.priority) {
        ChecklistPriority.MOST_REPEATED -> Pair(
            ext.chartAmber.copy(alpha = 0.16f),
            ext.chartAmber
        )
        ChecklistPriority.LESS_COMMON -> Pair(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            MaterialTheme.colorScheme.primary
        )
        ChecklistPriority.HAS_SCOPE -> Pair(
            ext.chartTeal.copy(alpha = 0.13f),
            ext.chartTeal
        )
        ChecklistPriority.MINOR_TOPIC -> Pair(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
            .testTag("checklist_row_${question.id}"),
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = ext.chartTeal,
                uncheckedColor = MaterialTheme.colorScheme.outline,
                checkmarkColor = Color.White
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("checklist_checkbox_${question.id}")
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = badgeBg
                ) {
                    Text(
                        text = question.priority.badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Text(
                    text = question.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (checked) FontWeight.Normal else FontWeight.Medium,
                    color = if (checked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
