package com.example.ui.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.FlashcardItem
import com.example.domain.model.FlashcardRating
import com.example.domain.model.Subject
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MedicalDiagramCard
import com.example.ui.components.StatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlashcardsPane(
    data: StudyHubData,
    onSelectFilter: (FlashcardFilterMode) -> Unit,
    onAutoCreateFromNotes: () -> Unit,
    onCreateCustomCard: (Subject?, String, String, String, Boolean) -> Unit,
    onReviewCard: (String, FlashcardRating) -> Unit,
    onToggleDifficult: (FlashcardItem) -> Unit,
    onDeleteCard: (String) -> Unit,
    onOpenQuestion: (String) -> Unit
) {
    var currentIndex by remember(data.flashcardFilter, data.flashcards.size) { mutableIntStateOf(0) }
    var isAnswerRevealed by remember(data.flashcardFilter, currentIndex) { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val safeIndex = if (data.flashcards.isEmpty()) 0 else currentIndex.coerceIn(0, data.flashcards.lastIndex)
    val activeCard = data.flashcards.getOrNull(safeIndex)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FlashcardFilterMode.entries) { mode ->
                    FilterChip(
                        selected = data.flashcardFilter == mode,
                        onClick = { onSelectFilter(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("flashcard_filter_${mode.name}")
                    )
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAutoCreateFromNotes,
                    modifier = Modifier.testTag("flashcards_auto_generate_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sync from Cached Notes")
                }
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("flashcards_create_custom_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Card")
                }
            }
        }

        if (activeCard == null) {
            item {
                val emptyTitle = when (data.flashcardFilter) {
                    FlashcardFilterMode.DUE -> "All Due Flashcards Reviewed"
                    FlashcardFilterMode.DIFFICULT -> "No Difficult Cards Marked"
                    FlashcardFilterMode.DIAGRAMS -> "No Diagram Flashcards Yet"
                    FlashcardFilterMode.ALL -> "No Flashcards Created Yet"
                }
                EmptyStateView(
                    title = emptyTitle,
                    message = "Tap \"Sync from Cached Notes\" to automatically build Q&A + Diagram flashcards from your Smart Exam Notes, or create a custom recall card.",
                    showIllustration = false,
                    actionLabel = "Sync from Cached Notes",
                    onAction = onAutoCreateFromNotes
                )
            }
        } else {
            // Active Spaced-Repetition Deck Card
            item(key = activeCard.id) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isAnswerRevealed = !isAnswerRevealed }
                        .testTag("flashcard_active_deck_card"),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusBadge(
                                    text = "Card ${safeIndex + 1} / ${data.flashcards.size}",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                StatusBadge(
                                    text = activeCard.subjectName.ifBlank { "MBBS" },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                if (activeCard.diagramSpec != null) {
                                    StatusBadge(
                                        text = "Diagram Card",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = { onToggleDifficult(activeCard) },
                                    modifier = Modifier.testTag("flashcard_difficult_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (activeCard.isDifficult) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = "Toggle difficult card",
                                        tint = if (activeCard.isDifficult) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteCard(activeCard.id) }) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete flashcard",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Text(
                            text = activeCard.chapterTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = activeCard.frontPrompt,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (!isAnswerRevealed) {
                            Button(
                                onClick = { isAnswerRevealed = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("flashcard_reveal_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tap to Reveal Answer & Diagram")
                            }
                        } else {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = activeCard.backAnswer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    activeCard.diagramSpec?.let { spec ->
                                        MedicalDiagramCard(
                                            diagram = spec,
                                            isGeneratingImage = false,
                                            imageErrorMessage = null,
                                            onGenerateIllustration = {}
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Rate Recall (SM-2 Spaced Repetition)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlashcardRating.entries.forEach { rating ->
                                    OutlinedButton(
                                        onClick = {
                                            isAnswerRevealed = false
                                            onReviewCard(activeCard.id, rating)
                                            if (safeIndex >= data.flashcards.lastIndex) currentIndex = 0
                                        },
                                        modifier = Modifier.testTag("flashcard_rate_${rating.name}")
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(rating.label, fontWeight = FontWeight.SemiBold)
                                            Text(rating.hint, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }

                            activeCard.questionId?.let { qId ->
                                TextButton(onClick = { onOpenQuestion(qId) }) {
                                    Text("Open Full Question & Smart Note →")
                                }
                            }
                        }
                    }
                }
            }

            if (data.flashcards.size > 1) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OutlinedButton(
                            onClick = {
                                isAnswerRevealed = false
                                currentIndex = if (safeIndex == 0) data.flashcards.lastIndex else safeIndex - 1
                            }
                        ) { Text("Previous Card") }
                        OutlinedButton(
                            onClick = {
                                isAnswerRevealed = false
                                currentIndex = (safeIndex + 1) % data.flashcards.size
                            }
                        ) { Text("Next Card") }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateFlashcardDialog(
            subjects = data.subjects,
            onDismiss = { showCreateDialog = false },
            onConfirm = { subj, chapter, front, back, difficult ->
                onCreateCustomCard(subj, chapter, front, back, difficult)
                showCreateDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateFlashcardDialog(
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onConfirm: (Subject?, String, String, String, Boolean) -> Unit
) {
    var selectedSubject by remember { mutableStateOf(subjects.firstOrNull()) }
    var chapter by remember { mutableStateOf("") }
    var front by remember { mutableStateOf("") }
    var back by remember { mutableStateOf("") }
    var difficult by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Study Flashcard") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (subjects.isNotEmpty()) {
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
                OutlinedTextField(
                    value = chapter,
                    onValueChange = { chapter = it },
                    label = { Text("Chapter / Topic") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = front,
                    onValueChange = { front = it },
                    label = { Text("Front Prompt / Question") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("flashcard_dialog_front_input")
                )
                OutlinedTextField(
                    value = back,
                    onValueChange = { back = it },
                    label = { Text("Back Answer / Key Exam Points") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("flashcard_dialog_back_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mark as Difficult ★")
                    Switch(checked = difficult, onCheckedChange = { difficult = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedSubject, chapter, front, back, difficult) },
                enabled = front.trim().length >= 3 && back.trim().length >= 3,
                modifier = Modifier.testTag("flashcard_dialog_save_button")
            ) { Text("Save Card") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
