package com.example.ui.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.PracticalVivaStation
import com.example.domain.model.Subject
import com.example.domain.model.VivaStationCategory
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MedicalDiagramCard
import com.example.ui.components.StatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticalVivaPane(
    data: StudyHubData,
    onSelectSubjectFilter: (String?) -> Unit,
    onSelectCategoryFilter: (VivaStationCategory?) -> Unit,
    onToggleMastered: (PracticalVivaStation) -> Unit,
    onGenerateAiStation: (Subject?, VivaStationCategory, String) -> Unit
) {
    var showAiDialog by remember { mutableStateOf(false) }
    var expandedStationId by remember { mutableStateOf<String?>(null) }
    val revealedAnswers = remember { mutableStateMapOf<String, Boolean>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Action & Readiness Summary
        item {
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
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                text = "Practical, OSCE & Table Viva",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${data.summary.masteredVivaStations}/${data.summary.totalVivaStations} stations mastered • Offline spotters, clinical cases & examiner traps",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { showAiDialog = true },
                            enabled = !data.isGeneratingViva,
                            modifier = Modifier.testTag("viva_generate_ai_button")
                        ) {
                            if (data.isGeneratingViva) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Creating...")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("AI Station")
                            }
                        }
                    }

                    // Subject filter chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = data.vivaSubjectFilterId == null,
                            onClick = { onSelectSubjectFilter(null) },
                            label = { Text("All Subjects") },
                            modifier = Modifier.testTag("viva_subject_all")
                        )
                        data.subjects.forEach { subj ->
                            FilterChip(
                                selected = data.vivaSubjectFilterId == subj.id,
                                onClick = { onSelectSubjectFilter(subj.id) },
                                label = { Text(subj.shortCode) },
                                modifier = Modifier.testTag("viva_subject_${subj.id}")
                            )
                        }
                    }

                    // Category filter chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = data.vivaCategoryFilter == null,
                            onClick = { onSelectCategoryFilter(null) },
                            label = { Text("All Formats") }
                        )
                        VivaStationCategory.entries.forEach { category ->
                            FilterChip(
                                selected = data.vivaCategoryFilter == category,
                                onClick = { onSelectCategoryFilter(category) },
                                label = { Text(category.label) },
                                modifier = Modifier.testTag("viva_category_${category.name}")
                            )
                        }
                    }
                }
            }
        }

        if (data.vivaStations.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No Viva Stations Match Filter",
                    message = "Reset filters or generate a custom MBBS OSCE / Instrument / Table Viva drill with Gemini AI.",
                    showIllustration = false,
                    actionLabel = "Generate Custom Viva Station",
                    onAction = { showAiDialog = true }
                )
            }
        } else {
            items(data.vivaStations, key = { it.id }) { station ->
                val isExpanded = expandedStationId == station.id || data.vivaStations.size == 1
                VivaStationCard(
                    station = station,
                    isExpanded = isExpanded,
                    revealedAnswers = revealedAnswers,
                    onToggleExpand = {
                        expandedStationId = if (isExpanded) null else station.id
                    },
                    onToggleAnswer = { key ->
                        revealedAnswers[key] = !(revealedAnswers[key] ?: false)
                    },
                    onToggleMastered = { onToggleMastered(station) }
                )
            }
        }
    }

    if (showAiDialog) {
        GenerateAiVivaStationDialog(
            subjects = data.subjects,
            onDismiss = { showAiDialog = false },
            onGenerate = { subj, cat, topic ->
                onGenerateAiStation(subj, cat, topic)
                showAiDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VivaStationCard(
    station: PracticalVivaStation,
    isExpanded: Boolean,
    revealedAnswers: Map<String, Boolean>,
    onToggleExpand: () -> Unit,
    onToggleAnswer: (String) -> Unit,
    onToggleMastered: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("viva_station_card_${station.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (station.isMastered) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusBadge(
                            text = station.subjectName,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        StatusBadge(
                            text = station.category.label,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (station.isCustomOrAi) {
                            StatusBadge(
                                text = "AI Generated",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    Text(
                        text = station.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = station.scenarioSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onToggleMastered,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("viva_master_toggle_${station.id}")
                ) {
                    Icon(
                        imageVector = if (station.isMastered) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = if (station.isMastered) "Mastered" else "Mark Mastered",
                        tint = if (station.isMastered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${station.questions.size} Examiner Q&As • ${station.identificationClues.size} Spotter Clues",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.testTag("viva_expand_button_${station.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MedicalServices,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isExpanded) "Hide Drill" else "Start OSCE Drill")
                }
            }

            if (isExpanded) {
                HorizontalDivider()

                if (station.identificationClues.isNotEmpty()) {
                    Text(
                        text = "Spotter & Identification Clues",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        station.identificationClues.forEach { clue ->
                            Text(
                                text = "• $clue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                station.linkedDiagram?.let { diag ->
                    MedicalDiagramCard(
                        diagram = diag,
                        isGeneratingImage = false,
                        imageErrorMessage = null,
                        onGenerateIllustration = {}
                    )
                }

                Text(
                    text = "Examiner Viva Questions",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                station.questions.forEachIndexed { index, qItem ->
                    val answerKey = "${station.id}_q_$index"
                    val isRevealed = revealedAnswers[answerKey] == true
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(
                                    text = "Q${index + 1} • ${qItem.marksOrWeight}",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                TextButton(
                                    onClick = { onToggleAnswer(answerKey) },
                                    modifier = Modifier.testTag("viva_reveal_${station.id}_$index")
                                ) {
                                    Icon(
                                        imageVector = if (isRevealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isRevealed) "Hide Answer" else "Reveal Answer & Trap")
                                }
                            }
                            Text(
                                text = qItem.prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            if (isRevealed) {
                                Text(
                                    text = "Model Answer: ${qItem.modelAnswer}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (qItem.examinerTrap.isNotBlank()) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.WarningAmber,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Examiner Trap: ${qItem.examinerTrap}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenerateAiVivaStationDialog(
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onGenerate: (Subject?, VivaStationCategory, String) -> Unit
) {
    var selectedSubject by remember { mutableStateOf(subjects.firstOrNull()) }
    var selectedCategory by remember { mutableStateOf(VivaStationCategory.INSTRUMENTS_SPOTTERS) }
    var topicInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Generate AI Viva / OSCE Station") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = topicInput,
                    onValueChange = { topicInput = it },
                    label = { Text("Instrument, Spotter, Case or Specimen") },
                    placeholder = { Text("e.g. Killian's Nasal Speculum / Snellen Chart") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("viva_ai_topic_input")
                )

                if (subjects.isNotEmpty()) {
                    Text("Subject", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subjects.forEach { subj ->
                            FilterChip(
                                selected = selectedSubject?.id == subj.id,
                                onClick = { selectedSubject = subj },
                                label = { Text(subj.shortCode) }
                            )
                        }
                    }
                }

                Text("Practical Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VivaStationCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(selectedSubject, selectedCategory, topicInput) },
                enabled = topicInput.trim().length >= 2,
                modifier = Modifier.testTag("viva_ai_confirm_button")
            ) {
                Text("Generate Station")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
