package com.example.ui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.pdf.LargePdfPageExtractor
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.SmartExamNote
import com.example.ui.components.StatusBadge
import java.text.DateFormat
import java.util.Date

@Composable
internal fun LargePdfPageRangeDialog(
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
internal fun QuestionGenerationPreviewCard(
    data: SmartNoteScreenData,
    activeNote: SmartExamNote?,
    onGenerateOrRegenerate: () -> Unit
) {
    val spec = data.parsedQuestion
    val relevance = activeNote?.relevanceStatus ?: com.example.domain.model.NoteRelevanceStatus.OFFLINE_BLUEPRINT
    val needsPrimaryAiAction = relevance != com.example.domain.model.NoteRelevanceStatus.VERIFIED

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("question_generation_preview_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (needsPrimaryAiAction) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            1.dp,
            if (needsPrimaryAiAction) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Exact Question Preview (ID: ${spec.questionId})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(
                    text = "${spec.subparts.size} Part(s)",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (spec.subparts.size >= 2) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    spec.subparts.forEach { part ->
                        Text(
                            text = "${part.label}) ${part.text}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                Text(
                    text = spec.exactQuestionText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            activeNote?.validationNote?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (needsPrimaryAiAction) {
                Button(
                    onClick = onGenerateOrRegenerate,
                    enabled = !data.isGeneratingNote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_generate_exact_answer_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (data.isGeneratingNote) {
                            "Generating Exact ${data.selectedMarks.label} Answer..."
                        } else {
                            "Generate Exact ${data.selectedMarks.label} Answer with AI"
                        }
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onGenerateOrRegenerate,
                    enabled = !data.isGeneratingNote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_regenerate_exact_answer_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Update,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Regenerate Exact ${data.selectedMarks.label} Answer with AI")
                }
            }
        }
    }
}

@Composable
internal fun NonBlockingBackgroundBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("background_generation_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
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
internal fun LevelNarrativeCard(
    badge: String,
    body: String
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
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusBadge(
                text = badge,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = formatExamRichText(body, autoBoldLeadingLabel = false),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

internal fun formatExamRichText(
    raw: String,
    autoBoldLeadingLabel: Boolean = true
): AnnotatedString = buildAnnotatedString {
    val text = raw.trim()
    if (text.isEmpty()) return@buildAnnotatedString

    if (text.contains("**")) {
        var idx = 0
        while (idx < text.length) {
            val open = text.indexOf("**", idx)
            if (open < 0) {
                append(text.substring(idx))
                break
            }
            if (open > idx) {
                append(text.substring(idx, open))
            }
            val close = text.indexOf("**", open + 2)
            if (close < 0) {
                append(text.substring(open + 2))
                break
            }
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append(text.substring(open + 2, close))
            }
            idx = close + 2
        }
        return@buildAnnotatedString
    }

    if (autoBoldLeadingLabel) {
        val colonIdx = text.indexOf(':')
        if (colonIdx in 3..72 && colonIdx + 1 < text.length) {
            val prefix = text.substring(0, colonIdx + 1)
            if (!prefix.contains('\n')) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(prefix)
                }
                append(text.substring(colonIdx + 1))
                return@buildAnnotatedString
            }
        }
    }
    append(text)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamSectionCard(section: ExamNoteSection) {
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
            Text(
                text = section.heading,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            if (section.summary.isNotBlank()) {
                Text(
                    text = formatExamRichText(section.summary, autoBoldLeadingLabel = true),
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
                        text = formatExamRichText(bullet, autoBoldLeadingLabel = true),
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
internal fun VivaPearlsCard(pearls: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
internal fun NoteFooterActions(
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = when {
                    note.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.OFFLINE_BLUEPRINT ->
                        "Question-Specific Offline Blueprint (${note.questionId}) • ${note.marks}M"
                    isInbuiltFallback ->
                        "Verified Exact Seed Answer (${note.questionId}) • ${note.marks}M Ready Offline"
                    else ->
                        "Saved & Relevance-Verified • v${note.contentVersion} • ${note.questionId} • Updated $updatedText"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (note.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.OFFLINE_BLUEPRINT) {
                    "This offline blueprint strictly matches your question's exact subparts with zero unrelated chapter topics. Tap 'Generate Exact Answer with AI' or 'Import from Study PDF' to save full university-depth answers."
                } else {
                    "This 3-level answer, table/flowchart & labelled diagram are verified for this exact question ID and work offline. You can regenerate with AI or synthesize from your own study PDF anytime."
                },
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
                    Text(
                        if (note.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.OFFLINE_BLUEPRINT) {
                            "Generate Exact Answer with AI"
                        } else {
                            "Regenerate with AI"
                        }
                    )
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
