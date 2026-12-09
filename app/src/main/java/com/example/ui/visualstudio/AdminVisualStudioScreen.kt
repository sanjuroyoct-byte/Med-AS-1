package com.example.ui.visualstudio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.visualstudio.VisualDiagramAsset
import com.example.domain.visualstudio.VisualDiagramLabel
import com.example.domain.visualstudio.VisualStudioTopicPackage
import com.example.domain.visualstudio.VisualSubjectTrack
import com.example.domain.visualstudio.VisualWorkflowStatus
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.theme.LocalMedAsColors

@Composable
fun AdminVisualStudioScreen(
    viewModel: VisualLearningStudioViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalMedAsColors.current

    var showCustomTopicDialog by remember { mutableStateOf(false) }
    var pendingUploadReplaceDiagramId by remember { mutableStateOf<String?>(null) }
    var pickedUploadUri by remember { mutableStateOf<Uri?>(null) }
    var editingDiagram by remember { mutableStateOf<VisualDiagramAsset?>(null) }
    var removingDiagram by remember { mutableStateOf<VisualDiagramAsset?>(null) }
    var showApproveDialog by remember { mutableStateOf(false) }
    var showWithdrawDialog by remember { mutableStateOf(false) }

    val diagramFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            pickedUploadUri = uri
        } else {
            pendingUploadReplaceDiagramId = null
        }
    }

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
                title = activePackage?.let { "Review: ${it.topicTitle}" } ?: "Admin Visual Studio",
                subtitle = activePackage?.let { "${it.subjectName} • ${it.chapterTitle} • v${it.versionNumber}" }
                    ?: "Upload Verified Diagrams, Edit Labels & Approve Content",
                onNavigateBack = {
                    if (activePackage != null) {
                        viewModel.openPackage(null)
                    } else {
                        onNavigateBack()
                    }
                },
                actions = {
                    if (state.adminAccess.isAdmin) {
                        IconButton(onClick = { viewModel.syncNow() }) {
                            Icon(Icons.Filled.Sync, contentDescription = "Sync Visual Studio")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (!state.adminAccess.isAdmin) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MedAsSurfaceCard(modifier = Modifier.widthIn(max = 520.dp)) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Administrator Verification Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Uploading verified diagrams, editing medical diagram labels, and approving Visual Learning Studio modules are restricted to verified Administrators.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onNavigateBack) {
                        Text("Return")
                    }
                }
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (activePackage != null) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 900.dp)
                        .fillMaxSize()
                ) {
                    // Persistent Admin Governance Header Bar for Active Topic Package
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Status: ${workflowLabel(activePackage.workflowStatus)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (activePackage.hasUnverifiedDiagrams) {
                                    Text(
                                        text = "Unverified diagram(s) flagged",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.chartAmber
                                    )
                                } else {
                                    Text(
                                        text = "All diagrams verified",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ext.chartTeal
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        pendingUploadReplaceDiagramId = null
                                        diagramFilePicker.launch(
                                            arrayOf("image/png", "image/jpeg", "image/webp", "image/svg+xml")
                                        )
                                    },
                                    enabled = !state.isBusy
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Upload Verified Diagram")
                                }
                                Button(
                                    onClick = { showApproveDialog = true },
                                    enabled = !state.isBusy
                                ) {
                                    Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Approve & Publish")
                                }
                                if (activePackage.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED) {
                                    OutlinedButton(
                                        onClick = { showWithdrawDialog = true },
                                        enabled = !state.isBusy
                                    ) {
                                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Withdraw")
                                    }
                                }
                            }
                        }
                    }

                    // Reuse the full 8-section student view with Admin per-diagram actions injected!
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
                        modifier = Modifier.weight(1f),
                        adminDiagramActions = { diagramId ->
                            val targetDiagram = activePackage.diagrams.firstOrNull { it.id == diagramId }
                            if (targetDiagram != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { editingDiagram = targetDiagram },
                                        enabled = !state.isBusy
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Edit Labels / Verify")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingUploadReplaceDiagramId = targetDiagram.id
                                            diagramFilePicker.launch(
                                                arrayOf("image/png", "image/jpeg", "image/webp", "image/svg+xml")
                                            )
                                        },
                                        enabled = !state.isBusy
                                    ) {
                                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Replace Diagram")
                                    }
                                    TextButton(
                                        onClick = { removingDiagram = targetDiagram },
                                        enabled = !state.isBusy
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Remove", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    )
                }
            } else {
                AdminVisualCatalogList(
                    state = state,
                    onSelectTrack = viewModel::selectTrack,
                    onSelectWorkflow = viewModel::selectWorkflowFilter,
                    onSearchChange = viewModel::updateSearchQuery,
                    onOpenPackage = { viewModel.openPackage(it.packageId) },
                    onGenerateForSyllabusOption = viewModel::generateForSyllabusTopic,
                    onOpenCustomDialog = { showCustomTopicDialog = true },
                    modifier = Modifier
                        .widthIn(max = 900.dp)
                        .fillMaxSize()
                )
            }
        }
    }

    // Dialog 1: Create custom 3rd MBBS visual topic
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

    // Dialog 2: Upload / Replace verified diagram metadata
    val currentPkg = activePackage
    val uploadUri = pickedUploadUri
    if (currentPkg != null && uploadUri != null) {
        val replacingAsset = pendingUploadReplaceDiagramId?.let { id ->
            currentPkg.diagrams.firstOrNull { it.id == id }
        }
        UploadVerifiedDiagramDialog(
            isReplacing = replacingAsset != null,
            initialTitle = replacingAsset?.title ?: "${currentPkg.topicTitle} — Verified Diagram",
            initialCaption = replacingAsset?.caption ?: "Verified educational diagram for ${currentPkg.chapterTitle}.",
            initialLabels = replacingAsset?.labels.orEmpty(),
            onDismiss = {
                pickedUploadUri = null
                pendingUploadReplaceDiagramId = null
            },
            onConfirm = { title, caption, labels ->
                val targetReplaceId = pendingUploadReplaceDiagramId
                pickedUploadUri = null
                pendingUploadReplaceDiagramId = null
                viewModel.uploadAdminVerifiedDiagram(
                    packageId = currentPkg.packageId,
                    sourceUri = uploadUri,
                    title = title,
                    caption = caption,
                    labels = labels,
                    replaceDiagramId = targetReplaceId
                )
            }
        )
    }

    // Dialog 3: Edit diagram labels & verification toggle
    val diagToEdit = editingDiagram
    if (currentPkg != null && diagToEdit != null) {
        EditDiagramLabelsDialog(
            diagram = diagToEdit,
            onDismiss = { editingDiagram = null },
            onSave = { title, caption, labels, markVerified ->
                editingDiagram = null
                viewModel.updateDiagramLabels(
                    packageId = currentPkg.packageId,
                    diagramId = diagToEdit.id,
                    newTitle = title,
                    newCaption = caption,
                    newLabels = labels,
                    markVerified = markVerified
                )
            }
        )
    }

    // Dialog 4: Remove diagram confirmation
    val diagToRemove = removingDiagram
    if (currentPkg != null && diagToRemove != null) {
        AlertDialog(
            onDismissRequest = { removingDiagram = null },
            title = { Text("Remove Incorrect Diagram?") },
            text = {
                Text("Remove \"${diagToRemove.title}\" from ${currentPkg.topicTitle}? You can upload a verified replacement diagram at any time.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        removingDiagram = null
                        viewModel.removeDiagram(currentPkg.packageId, diagToRemove.id)
                    }
                ) {
                    Text("Remove Diagram")
                }
            },
            dismissButton = {
                TextButton(onClick = { removingDiagram = null }) { Text("Cancel") }
            }
        )
    }

    // Dialog 5: Approve & Publish package
    if (currentPkg != null && showApproveDialog) {
        var reviewerNote by remember(currentPkg.packageId) {
            mutableStateOf(currentPkg.adminReviewerNote.ifBlank { "Reviewed and verified for 3rd MBBS students." })
        }
        var verifyAll by remember(currentPkg.packageId) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showApproveDialog = false },
            title = { Text("Approve & Publish Topic") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Publish \"${currentPkg.topicTitle}\" (${currentPkg.subjectName}) to all 3rd MBBS students.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reviewerNote,
                        onValueChange = { reviewerNote = it },
                        label = { Text("Admin Verification Note") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = verifyAll, onCheckedChange = { verifyAll = it })
                        Text(
                            text = "Mark all valid diagrams in this topic as Verified",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showApproveDialog = false
                        viewModel.approveAndPublishPackage(currentPkg.packageId, reviewerNote, verifyAll)
                    }
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Approve & Publish")
                }
            },
            dismissButton = {
                TextButton(onClick = { showApproveDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Dialog 6: Withdraw package
    if (currentPkg != null && showWithdrawDialog) {
        var reason by remember(currentPkg.packageId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWithdrawDialog = false },
            title = { Text("Withdraw from Student Publication") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Students will no longer see \"${currentPkg.topicTitle}\" until you re-approve it.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Revision Reason") },
                        placeholder = { Text("e.g., Updating diagram labels for accuracy") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWithdrawDialog = false
                        viewModel.withdrawPackage(currentPkg.packageId, reason)
                    }
                ) {
                    Text("Withdraw")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWithdrawDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminVisualCatalogList(
    state: VisualLearningStudioUiState,
    onSelectTrack: (VisualSubjectTrack?) -> Unit,
    onSelectWorkflow: (VisualWorkflowStatus?) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenPackage: (VisualStudioTopicPackage) -> Unit,
    onGenerateForSyllabusOption: (com.example.domain.visualstudio.VisualSyllabusTopicOption) -> Unit,
    onOpenCustomDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    val visiblePackages = remember(state.allPackages, state.selectedTrack, state.workflowFilter, state.searchQuery) {
        state.adminVisiblePackages()
    }
    val pendingCount = remember(state.allPackages) {
        state.allPackages.count { it.workflowStatus == VisualWorkflowStatus.NEEDS_REVIEW || it.hasUnverifiedDiagrams }
    }
    val publishedCount = remember(state.allPackages) {
        state.allPackages.count { it.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED }
    }
    val filteredSyllabus = remember(state.syllabusOptions, state.searchQuery) {
        state.filteredSyllabusOptions()
    }
    val existingIds = remember(state.allPackages) { state.allPackages.map { it.packageId }.toSet() }

    LazyColumn(
        modifier = modifier.testTag("admin_visual_studio_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Visual Learning Studio Governance",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$publishedCount published • $pendingCount awaiting diagram review. Upload verified diagrams, edit labels, replace errors & publish to 3rd MBBS students.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = onOpenCustomDialog,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generate New 3rd MBBS Topic for Review")
                }
            }
        }

        if (state.isBusy) {
            item {
                MedAsSurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(state.busyLabel.ifBlank { "Working..." }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Subject Filter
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

        // Workflow Filter
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.workflowFilter == null,
                    onClick = { onSelectWorkflow(null) },
                    label = { Text("All Statuses") }
                )
                FilterChip(
                    selected = state.workflowFilter == VisualWorkflowStatus.NEEDS_REVIEW,
                    onClick = { onSelectWorkflow(VisualWorkflowStatus.NEEDS_REVIEW) },
                    label = { Text("Needs Review") }
                )
                FilterChip(
                    selected = state.workflowFilter == VisualWorkflowStatus.APPROVED_PUBLISHED,
                    onClick = { onSelectWorkflow(VisualWorkflowStatus.APPROVED_PUBLISHED) },
                    label = { Text("Published") }
                )
                FilterChip(
                    selected = state.workflowFilter == VisualWorkflowStatus.WITHDRAWN,
                    onClick = { onSelectWorkflow(VisualWorkflowStatus.WITHDRAWN) },
                    label = { Text("Withdrawn") }
                )
            }
        }

        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Filter topics, chapters, or subjects...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
            )
        }

        items(visiblePackages, key = { it.packageId }) { pkg ->
            MedAsSurfaceCard(
                modifier = Modifier.clickable { onOpenPackage(pkg) },
                borderColor = if (pkg.workflowStatus == VisualWorkflowStatus.NEEDS_REVIEW || pkg.hasUnverifiedDiagrams) {
                    ext.chartAmber.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${pkg.subjectName} • ${pkg.chapterTitle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = if (pkg.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED && !pkg.hasUnverifiedDiagrams) {
                                Icons.Filled.Verified
                            } else {
                                Icons.Filled.Warning
                            },
                            contentDescription = null,
                            tint = if (pkg.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED && !pkg.hasUnverifiedDiagrams) {
                                ext.chartTeal
                            } else {
                                ext.chartAmber
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = workflowLabel(pkg.workflowStatus),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (pkg.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED) ext.chartTeal else ext.chartAmber
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = pkg.topicTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val verifiedDiagCount = pkg.diagrams.count { it.isVerified && !it.flaggedForReview }
                        Text(
                            text = "Diagrams: $verifiedDiagCount/${pkg.diagrams.size} verified • Flowcharts: ${pkg.flowcharts.size} • Tables: ${pkg.classificationTables.size} • v${pkg.versionNumber}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
        }

        // Quick Syllabus Generator for Admin
        item {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Create Draft from Official 3rd MBBS Syllabus",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(filteredSyllabus.take(15), key = { "adm_syl_${it.topicKey}" }) { opt ->
            val exists = opt.topicKey in existingIds
            MedAsSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(opt.chapterTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(opt.topicTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (exists) {
                        OutlinedButton(
                            onClick = {
                                state.allPackages.firstOrNull { it.packageId == opt.topicKey }?.let(onOpenPackage)
                            }
                        ) { Text("Review") }
                    } else {
                        Button(
                            onClick = { onGenerateForSyllabusOption(opt) },
                            enabled = !state.isBusy
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Draft")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadVerifiedDiagramDialog(
    isReplacing: Boolean,
    initialTitle: String,
    initialCaption: String,
    initialLabels: List<VisualDiagramLabel>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, List<VisualDiagramLabel>) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var caption by remember { mutableStateOf(initialCaption) }
    var labelsText by remember {
        mutableStateOf(
            initialLabels.joinToString("\n") { "${it.marker} | ${it.label} | ${it.explanation}" }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isReplacing) "Replace with Verified Diagram" else "Attach Verified Diagram") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "This file will be stored as an Admin-verified educational diagram for this exact syllabus topic.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Diagram Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Medical Caption") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = labelsText,
                    onValueChange = { labelsText = it },
                    label = { Text("Diagram Labels (one per line: Marker | Label | Explanation)") },
                    placeholder = { Text("1 | Pars tensa | Vibratory zone with 3 layers\n2 | Umbo | Tip of malleus handle") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedLabels = parseLabelsBlock(labelsText)
                    onConfirm(title, caption, parsedLabels)
                },
                enabled = title.isNotBlank()
            ) {
                Text(if (isReplacing) "Replace & Verify" else "Upload & Verify")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditDiagramLabelsDialog(
    diagram: VisualDiagramAsset,
    onDismiss: () -> Unit,
    onSave: (String, String, List<VisualDiagramLabel>, Boolean) -> Unit
) {
    var title by remember(diagram.id) { mutableStateOf(diagram.title) }
    var caption by remember(diagram.id) { mutableStateOf(diagram.caption) }
    var markVerified by remember(diagram.id) { mutableStateOf(diagram.isVerified) }
    val editableLabels = remember(diagram.id) {
        mutableStateListOf<VisualDiagramLabel>().apply {
            addAll(diagram.labels)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Diagram Labels & Verification") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Diagram Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Caption") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = markVerified, onCheckedChange = { markVerified = it })
                    Text(
                        text = "Mark diagram medically verified (clears review flag)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Label Key (${editableLabels.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            val nextMarker = (editableLabels.size + 1).toString()
                            editableLabels.add(VisualDiagramLabel(marker = nextMarker, label = "", explanation = ""))
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Label")
                    }
                }

                editableLabels.forEachIndexed { index, item ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = item.marker,
                                    onValueChange = { editableLabels[index] = item.copy(marker = it) },
                                    label = { Text("Tag") },
                                    singleLine = true,
                                    modifier = Modifier.width(68.dp)
                                )
                                OutlinedTextField(
                                    value = item.label,
                                    onValueChange = { editableLabels[index] = item.copy(label = it) },
                                    label = { Text("Anatomical / Clinical Label") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { editableLabels.removeAt(index) }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Delete label",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = item.explanation,
                                onValueChange = { editableLabels[index] = item.copy(explanation = it) },
                                label = { Text("Short Explanation") },
                                singleLine = false,
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleaned = editableLabels
                        .map {
                            it.copy(
                                marker = it.marker.trim().ifBlank { "•" },
                                label = it.label.trim(),
                                explanation = it.explanation.trim()
                            )
                        }
                        .filter { it.label.isNotBlank() }
                    onSave(title, caption, cleaned, markVerified)
                }
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun parseLabelsBlock(raw: String): List<VisualDiagramLabel> {
    if (raw.isBlank()) return emptyList()
    return raw.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .mapIndexedNotNull { idx, line ->
            val parts = line.split("|").map { it.trim() }
            when {
                parts.size >= 3 -> VisualDiagramLabel(
                    marker = parts[0].ifBlank { (idx + 1).toString() },
                    label = parts[1],
                    explanation = parts[2]
                )
                parts.size == 2 -> VisualDiagramLabel(
                    marker = (idx + 1).toString(),
                    label = parts[0],
                    explanation = parts[1]
                )
                else -> VisualDiagramLabel(
                    marker = (idx + 1).toString(),
                    label = parts[0],
                    explanation = ""
                )
            }.takeIf { it.label.isNotBlank() }
        }
}

private fun workflowLabel(status: VisualWorkflowStatus): String = when (status) {
    VisualWorkflowStatus.APPROVED_PUBLISHED -> "Published"
    VisualWorkflowStatus.NEEDS_REVIEW -> "Needs Review"
    VisualWorkflowStatus.WITHDRAWN -> "Withdrawn"
    VisualWorkflowStatus.AI_DRAFT -> "AI Draft"
}
