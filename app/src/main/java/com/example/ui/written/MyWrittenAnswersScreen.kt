package com.example.ui.written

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.HandwrittenSubmissionStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusBadge
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MyWrittenAnswersScreen(
    viewModel: MyWrittenAnswersViewModel,
    onNavigateBack: () -> Unit,
    onOpenResult: (collegeId: String, submissionId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var statusFilter by remember { mutableStateOf<HandwrittenSubmissionStatus?>(null) }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("My Written Answers") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("written_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (state.isLoading) {
                LoadingStateView(label = "Loading written answers...", modifier = Modifier.align(Alignment.Center))
            } else {
                val filteredSubs = state.submissions.filter { statusFilter == null || it.status == statusFilter }
                val fmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

                LazyColumn(
                    modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        WrittenAnswerComposerPane(
                            state = state,
                            viewModel = viewModel,
                            onCameraPermissionDenied = {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Camera permission denied. Grant Camera permission or use Gallery / PDF upload.")
                                }
                            }
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Submission History (${state.submissions.size})", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = statusFilter == null,
                                    onClick = { statusFilter = null },
                                    label = { Text("All (${state.submissions.size})") }
                                )
                                HandwrittenSubmissionStatus.entries.forEach { st ->
                                    val count = state.submissions.count { it.status == st }
                                    FilterChip(
                                        selected = statusFilter == st,
                                        onClick = { statusFilter = st },
                                        label = { Text("${st.label} ($count)") }
                                    )
                                }
                            }
                        }
                    }

                    if (filteredSubs.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No Handwritten Submissions Yet",
                                message = "Write your answer on paper, capture photos or scan PDFs above, and save a draft or submit for evaluation.",
                                showIllustration = false
                            )
                        }
                    } else {
                        items(filteredSubs, key = { it.id }) { sub ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${sub.subjectName} • ${sub.questionType} (${sub.maxMarks}M)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        StatusBadge(
                                            text = sub.status.label,
                                            containerColor = when (sub.status) {
                                                HandwrittenSubmissionStatus.EVALUATED -> MaterialTheme.colorScheme.primaryContainer
                                                HandwrittenSubmissionStatus.REVISION_REQUIRED -> MaterialTheme.colorScheme.errorContainer
                                                else -> MaterialTheme.colorScheme.secondaryContainer
                                            },
                                            contentColor = when (sub.status) {
                                                HandwrittenSubmissionStatus.EVALUATED -> MaterialTheme.colorScheme.onPrimaryContainer
                                                HandwrittenSubmissionStatus.REVISION_REQUIRED -> MaterialTheme.colorScheme.onErrorContainer
                                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                                            }
                                        )
                                    }
                                    Text(sub.questionText, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                    Text(
                                        text = "${sub.pages.size} page(s) • Updated ${fmt.format(Date(sub.updatedAtEpochMs))}" +
                                            (sub.humanEvaluation?.let { " • Official Marks: ${it.awardedMarks}/${it.maxMarks}" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onOpenResult(sub.collegeId, sub.id) },
                                            modifier = Modifier.testTag("written_view_result_${sub.id}")
                                        ) {
                                            Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("View Result")
                                        }
                                        if (sub.status == HandwrittenSubmissionStatus.DRAFT ||
                                            sub.status == HandwrittenSubmissionStatus.REVISION_REQUIRED ||
                                            sub.status == HandwrittenSubmissionStatus.AI_FEEDBACK_AVAILABLE
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.loadSubmissionIntoComposer(sub) },
                                                modifier = Modifier.testTag("written_edit_draft_${sub.id}")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(if (sub.status == HandwrittenSubmissionStatus.REVISION_REQUIRED) "Resubmit" else "Edit Draft")
                                            }
                                        }
                                        if (sub.status == HandwrittenSubmissionStatus.DRAFT ||
                                            sub.status == HandwrittenSubmissionStatus.AI_FEEDBACK_AVAILABLE
                                        ) {
                                            IconButton(onClick = { viewModel.deleteDraft(sub) }) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete draft")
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
}
