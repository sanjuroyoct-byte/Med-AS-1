package com.example.ui.coverage

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.BackgroundPrepProgress
import com.example.domain.model.NotePrepQueueSummary
import com.example.domain.model.SubjectCoverageStat
import com.example.domain.model.UiState
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmPriorityBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoverageScreen(
    viewModel: CoverageViewModel,
    onOpenQuestionBank: (subjectId: String?, highYieldOnly: Boolean, sourceTab: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val importState by viewModel.customImportState.collectAsStateWithLifecycle()

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val defaultSubject = (state as? UiState.Success)?.data?.availableSubjects
            ?.firstOrNull { it.isTmSupported }?.id ?: "subj_ophth"
        viewModel.onFilePicked(uri, defaultSubject)
    }

    Box(
        modifier = modifier.fillMaxSize(),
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
                val overview = data.overview
                val completionFraction = if (overview.totalImportedQuestions > 0) {
                    overview.completedAnswers.toFloat() / overview.totalImportedQuestions.toFloat()
                } else {
                    0f
                }

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Question Bank & Coverage",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Honest tracking of imported Times Medico banks, answer readiness, high-yield priorities, and overlap links.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    importState.feedbackMessage?.let { msg ->
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (importState.isError) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (importState.isError) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = viewModel::clearFeedback) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Dismiss import notice"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Overall Question Coverage Summary
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Overall Syllabus Coverage",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    TmPriorityBadge(
                                        label = "${overview.importedBatchesCount} TM Banks"
                                    )
                                }

                                LinearProgressIndicator(
                                    progress = { completionFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(MaterialTheme.shapes.extraSmall)
                                )

                                Text(
                                    text = "${overview.completedAnswers} of ${overview.totalImportedQuestions} TM questions have completed Smart Exam Notes (${(completionFraction * 100).toInt()}%). Open any question to generate 3-level answers and labelled diagrams.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StatTile(
                                        label = "Imported TM",
                                        value = "${overview.totalImportedQuestions}",
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatTile(
                                        label = "High-Yield 5★+",
                                        value = "${overview.highYieldCompleted}/${overview.highYieldTotal}",
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatTile(
                                        label = "Pending",
                                        value = "${overview.pendingAnswers}",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StatTile(
                                        label = "Awaiting Check",
                                        value = "${overview.awaitingVerificationCount}",
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatTile(
                                        label = "Overlap Links",
                                        value = "${overview.duplicateLinksCount}",
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatTile(
                                        label = "Additional Qs",
                                        value = "${overview.additionalSyllabusCount}",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onOpenQuestionBank(null, false, "TM_ORIGINAL") },
                                        modifier = Modifier.testTag("coverage_browse_all_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Browse All Questions")
                                    }

                                    OutlinedButton(
                                        onClick = { onOpenQuestionBank(null, true, "TM_ORIGINAL") },
                                        modifier = Modifier.testTag("coverage_high_yield_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("High-Yield Only")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            onOpenQuestionBank(null, false, "ADDITIONAL_SYLLABUS")
                                        },
                                        modifier = Modifier.testTag("coverage_additional_qs_button")
                                    ) {
                                        Text("Additional Syllabus Qs")
                                    }
                                }
                            }
                        }
                    }

                    // Offline Notes Pre-Generation Priority Queue Card
                    item {
                        PreGenerationQueueCard(
                            summary = data.queueSummary,
                            progress = data.prepProgress,
                            onPrepareNextBatch = viewModel::runNextPrepBatch,
                            onRetryFailed = viewModel::retryFailedPrepItems,
                            onDismissMessage = viewModel::clearPrepMessage
                        )
                    }

                    // Subject Breakdown
                    item {
                        Text(
                            text = "Subject-Wise Question Coverage",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    items(data.subjectStats, key = { it.subject.id }) { stat ->
                        SubjectCoverageCard(
                            stat = stat,
                            onClick = { onOpenQuestionBank(stat.subject.id, false, "TM_ORIGINAL") }
                        )
                    }

                    // Official TM Star Rating Legend
                    item {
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
                                    text = "TM Star Rating Legend (Preserved Verbatim)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "• ***** (and 6★/7★): Most repeated university exam questions\n• *** (and ****): Less commonly repeated questions\n• *: Important questions having a scope\n• Unstarred: Minor topics — preserved completely without invented stars",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Imported Bundles & Custom Import
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Imported TM Question Banks",
                                style = MaterialTheme.typography.titleMedium
                            )
                            OutlinedButton(
                                onClick = {
                                    documentPickerLauncher.launch(
                                        arrayOf("text/plain", "text/markdown", "text/*")
                                    )
                                },
                                modifier = Modifier.testTag("coverage_import_custom_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import .txt File")
                            }
                        }
                    }

                    items(data.importBatches, key = { it.id }) { batch ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = batch.sourceTitle,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${batch.edition} • ${batch.totalQuestionsParsed} questions parsed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    text = if (batch.isBundledOfficial) "Official TM" else "User File",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (importState.isDialogOpen) {
        val subjects = (state as? UiState.Success)?.data?.availableSubjects.orEmpty()
        AlertDialog(
            onDismissRequest = viewModel::dismissImportDialog,
            title = { Text("Import Custom TM Question File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose the target subject for this document. Identical files cannot be re-imported twice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = importState.customTitle,
                        onValueChange = viewModel::onImportTitleChanged,
                        label = { Text("Source Title (Optional)") },
                        placeholder = { Text("Uses filename if left blank") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Target Subject",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subjects.forEach { subj ->
                            FilterChip(
                                selected = importState.selectedSubjectId == subj.id,
                                onClick = { viewModel.onImportSubjectSelected(subj.id) },
                                label = { Text(subj.shortCode) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmCustomImport,
                    enabled = !importState.isImporting,
                    modifier = Modifier.testTag("confirm_custom_import_button")
                ) {
                    Text(if (importState.isImporting) "Importing..." else "Import")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissImportDialog) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectCoverageCard(
    stat: SubjectCoverageStat,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("coverage_subject_${stat.subject.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stat.subject.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (stat.subject.isTmSupported) {
                        TmPriorityBadge(label = stat.subject.shortCode)
                    }
                }

                if (stat.totalTmQuestions == 0 && stat.additionalSyllabusCount == 0) {
                    Text(
                        text = "No TM question bank imported for this subject.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusBadge(
                            text = "${stat.totalTmQuestions} TM Qs",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        StatusBadge(
                            text = "${stat.laqCount} LAQ • ${stat.saqVsaqCount} SAQ",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusBadge(
                            text = "${stat.highYieldCount} High-Yield",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        StatusBadge(
                            text = "${stat.completedAnswers}/${stat.totalTmQuestions} Completed",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open ${stat.subject.name} questions",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreGenerationQueueCard(
    summary: NotePrepQueueSummary,
    progress: BackgroundPrepProgress,
    onPrepareNextBatch: () -> Unit,
    onRetryFailed: () -> Unit,
    onDismissMessage: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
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
                Text(
                    text = "Offline Note Preparation Queue",
                    style = MaterialTheme.typography.titleMedium
                )
                StatusBadge(
                    text = "${summary.completedCount}/${summary.totalCount} Ready",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Text(
                text = "Priority order: 1. ASRAM 1st Internal (${summary.tier1AsramPending}) • 2. High-Yield TM (${summary.tier2HighYieldPending}) • 3. Other TM (${summary.tier3OtherTmPending}) • 4. Additional (${summary.tier4AdditionalPending}).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (progress.isBatchRunning && progress.currentBatchLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = progress.currentBatchLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            progress.lastBatchMessage?.let { msg ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (progress.lastBatchIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissMessage) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss batch notice",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPrepareNextBatch,
                    enabled = !progress.isBatchRunning && summary.queuedCount > 0,
                    modifier = Modifier.testTag("coverage_prepare_batch_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (progress.isBatchRunning) {
                            "Preparing Batch..."
                        } else {
                            "Prepare Next Batch (3 Qs)"
                        }
                    )
                }

                if (summary.failedCount > 0) {
                    OutlinedButton(
                        onClick = onRetryFailed,
                        enabled = !progress.isBatchRunning,
                        modifier = Modifier.testTag("coverage_retry_failed_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Failed (${summary.failedCount})")
                    }
                }
            }
        }
    }
}
