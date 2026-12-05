package com.example.ui.study

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.RevisionBookEntry
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmStarRatingPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RevisionBookPane(
    data: StudyHubData,
    onQueryChange: (String) -> Unit,
    onSelectSubjectFilter: (String?) -> Unit,
    onUpdatePersonalNotes: (questionId: String, notes: String) -> Unit,
    onRemoveEntry: (questionId: String) -> Unit,
    onExportPdf: (Uri) -> Unit,
    onOpenQuestion: (String) -> Unit,
    onOpenSmartNote: (questionId: String, marks: Int) -> Unit
) {
    var editingEntry by remember { mutableStateOf<RevisionBookEntry?>(null) }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            onExportPdf(uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = data.revisionQuery,
                onValueChange = onQueryChange,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                label = { Text("Search saved questions & personal notes") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("revision_book_search_input")
            )
        }

        if (data.subjects.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = data.revisionSubjectFilterId == null,
                            onClick = { onSelectSubjectFilter(null) },
                            label = { Text("All Subjects") }
                        )
                    }
                    items(data.subjects, key = { "rev_subj_${it.id}" }) { subject ->
                        FilterChip(
                            selected = data.revisionSubjectFilterId == subject.id,
                            onClick = { onSelectSubjectFilter(subject.id) },
                            label = { Text(subject.shortCode) }
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    pdfExportLauncher.launch("MED_SIGN_Revision_Book_${System.currentTimeMillis() / 1000}.pdf")
                },
                enabled = data.revisionEntries.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("revision_book_export_pdf_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Export Revision Book to PDF (${data.revisionEntries.size})")
            }
        }

        if (data.revisionEntries.isEmpty()) {
            item {
                EmptyStateView(
                    title = "Revision Book is Empty",
                    message = "Open any TM question or Smart Exam Note and tap \"Save to Revision Book\" to build your personal high-yield revision notebook with PDF export.",
                    showIllustration = false
                )
            }
        } else {
            items(data.revisionEntries, key = { it.id }) { entry ->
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
                                TmStarRatingPill(
                                    starCount = entry.starCount,
                                    originalStarMark = entry.originalStarMark
                                )
                                StatusBadge(
                                    text = "${entry.marks}M",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (entry.hasCachedNote) {
                                    StatusBadge(
                                        text = "Cached Offline",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (entry.hasDiagrams) {
                                    StatusBadge(
                                        text = "Diagrams",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            IconButton(onClick = { onRemoveEntry(entry.questionId) }) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Remove from Revision Book",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = entry.originalQuestion,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${entry.subjectName} • ${entry.chapterTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (entry.personalNotes.isNotBlank()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                            ) {
                                Text(
                                    text = "Personal Note: ${entry.personalNotes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingEntry = entry },
                                modifier = Modifier.testTag("revision_edit_note_${entry.questionId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EditNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (entry.personalNotes.isBlank()) "Add Personal Note" else "Edit Note")
                            }
                            Button(onClick = { onOpenSmartNote(entry.questionId, entry.marks) }) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Open Answer")
                            }
                            TextButton(onClick = { onOpenQuestion(entry.questionId) }) {
                                Text("Question Details")
                            }
                        }
                    }
                }
            }
        }
    }

    editingEntry?.let { entry ->
        var noteText by remember(entry.id) { mutableStateOf(entry.personalNotes) }
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("Personal Revision Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = entry.originalQuestion,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Mnemonics, viva cues, page refs...") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("revision_personal_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdatePersonalNotes(entry.questionId, noteText)
                        editingEntry = null
                    },
                    modifier = Modifier.testTag("revision_personal_note_save")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) { Text("Cancel") }
            }
        )
    }
}
