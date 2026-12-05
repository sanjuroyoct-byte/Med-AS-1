package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.data.college.ParsedSyllabusDraftNode
import com.example.data.college.SyllabusImportParser
import com.example.domain.model.CollegeSyllabusNodeItem
import com.example.domain.model.SyllabusDifficulty
import com.example.domain.model.SyllabusDocType
import com.example.domain.model.SyllabusExtractionStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.adminSyllabusDocsContent(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    val exam = state.selectedExam
    if (state.selectedCollege == null || exam == null) {
        item {
            EmptyStateView(
                title = "Select College & Examination First",
                message = "Create or select a college and examination in the Colleges & Exams tab before uploading official syllabi.",
                showIllustration = false
            )
        }
        return
    }

    item {
        OfficialSyllabusUploadCard(state = state, viewModel = viewModel)
    }

    item {
        ManualSyllabusNodeCard(state = state, viewModel = viewModel)
    }

    item {
        Text(
            text = "Uploaded Official Documents (${state.syllabusDocs.size})",
            style = MaterialTheme.typography.titleMedium
        )
    }

    if (state.syllabusDocs.isEmpty()) {
        item {
            EmptyStateView(
                title = "No Official Documents Uploaded",
                message = "Upload official syllabus PDFs, circulars, timetables, or topic lists above.",
                showIllustration = false
            )
        }
    } else {
        items(state.syllabusDocs, key = { it.id }) { doc ->
            val fmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(doc.documentName, style = MaterialTheme.typography.titleSmall)
                        }
                        StatusBadge(
                            text = if (doc.published) "Published" else "Draft",
                            containerColor = if (doc.published) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (doc.published) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadge(doc.docType.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        StatusBadge(
                            doc.extractionStatus.label,
                            if (doc.extractionStatus == SyllabusExtractionStatus.INVALID_FILE) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                            if (doc.extractionStatus == SyllabusExtractionStatus.INVALID_FILE) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = "Source: ${doc.sourceLabel} • Uploaded ${if (doc.uploadedAtEpochMs > 0) fmt.format(Date(doc.uploadedAtEpochMs)) else "Just now"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (doc.extractedPreviewText.isNotBlank()) {
                        Text(
                            text = doc.extractedPreviewText.take(240),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    item {
        Text(
            text = "Structured Syllabus Hierarchy (${state.syllabusNodes.size} Topics)",
            style = MaterialTheme.typography.titleMedium
        )
    }

    items(state.syllabusNodes, key = { it.id }) { node ->
        SyllabusNodeAdminRow(node = node, viewModel = viewModel)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfficialSyllabusUploadCard(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    var selectedDocType by remember { mutableStateOf(SyllabusDocType.SYLLABUS_PDF) }
    var sourceLabel by remember { mutableStateOf("University / College Official Circular") }
    var subjectName by remember { mutableStateOf(state.examSubjects.firstOrNull()?.subjectName ?: "Community Medicine (PSM)") }
    var docNameOverride by remember { mutableStateOf("") }
    var useAiOcr by remember { mutableStateOf(true) }
    var publishImmediately by remember { mutableStateOf(true) }
    var pastedTopicList by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            viewModel.extractDocumentForReview(uri, selectedDocType, subjectName, useAiOcr)
        }
    }

    val pending = state.pendingExtraction
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Import Official Syllabus / Circular / Timetable", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Preserves verbatim syllabus wording and never invents missing topics. Review extracted lines before publishing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SyllabusDocType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedDocType == t,
                        onClick = { selectedDocType = t },
                        label = { Text(t.label) },
                        modifier = Modifier.testTag("admin_doctype_${t.name}")
                    )
                }
            }
            OutlinedTextField(
                value = subjectName,
                onValueChange = { subjectName = it },
                label = { Text("Target Subject Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sourceLabel,
                onValueChange = { sourceLabel = it },
                label = { Text("Official Source (e.g. Academic Cell / Dean Circular)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Use AI Verbatim Extraction on PDF/Image", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = useAiOcr, onCheckedChange = { useAiOcr = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Publish to Enrolled Students", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = publishImmediately, onCheckedChange = { publishImmediately = it })
            }
            Button(
                onClick = { picker.launch(arrayOf("application/pdf", "image/*", "text/plain", "text/csv")) },
                enabled = !state.isExtractingDocument && !state.isBusy,
                modifier = Modifier.fillMaxWidth().testTag("admin_pick_syllabus_file_button")
            ) {
                if (state.isExtractingDocument) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.UploadFile, contentDescription = null)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (state.isExtractingDocument) "Extracting Verbatim Content..." else "Pick Official PDF / Circular / Text File")
            }

            if (pending != null) {
                var editedPreview by remember(pending) { mutableStateOf(pending.extractedPreviewText) }
                var editedStatus by remember(pending) { mutableStateOf(pending.extractionStatus) }
                val finalDocName = docNameOverride.ifBlank { pending.documentName }

                Surface(
                    color = if (editedStatus == SyllabusExtractionStatus.INVALID_FILE || editedStatus == SyllabusExtractionStatus.INCOMPLETE_SCANNED) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null)
                            Text(
                                text = "${finalDocName} • ${editedStatus.label} (${pending.draftNodes.size} topics)",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        pending.warningMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(
                            value = editedPreview,
                            onValueChange = { editedPreview = it },
                            label = { Text("Verified Verbatim Text (Edit if OCR missed any line)") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                SyllabusExtractionStatus.VERIFIED,
                                SyllabusExtractionStatus.NEEDS_REVIEW,
                                SyllabusExtractionStatus.INCOMPLETE_SCANNED
                            ).forEach { st ->
                                FilterChip(
                                    selected = editedStatus == st,
                                    onClick = { editedStatus = st },
                                    label = { Text(st.label) }
                                )
                            }
                        }
                        val resolvedNodes = remember(editedPreview, pending) {
                            if (editedPreview == pending.extractedPreviewText && pending.draftNodes.isNotEmpty()) {
                                pending.draftNodes
                            } else {
                                SyllabusImportParser.parseVerbatimTopicList(editedPreview, subjectName)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    viewModel.uploadOfficialDocumentAndCommitDrafts(
                                        docType = selectedDocType,
                                        sourceLabel = sourceLabel,
                                        fileUri = pickedUri,
                                        documentName = finalDocName,
                                        extractionStatus = editedStatus,
                                        previewText = editedPreview,
                                        subjectId = subjectName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "subj" },
                                        subjectName = subjectName,
                                        draftNodes = resolvedNodes,
                                        published = publishImmediately
                                    )
                                },
                                enabled = !state.isBusy,
                                modifier = Modifier.testTag("admin_commit_extracted_syllabus_button")
                            ) {
                                Text("Save Doc & ${resolvedNodes.size} Topics")
                            }
                            OutlinedButton(onClick = { viewModel.clearPendingExtraction() }) {
                                Text("Discard")
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = pastedTopicList,
                onValueChange = { pastedTopicList = it },
                label = { Text("Or Paste Verbatim Topic List (Use 'UNIT X:' and '- Topic')") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("admin_paste_topic_list_input")
            )
            OutlinedButton(
                onClick = {
                    val nodes = SyllabusImportParser.parseVerbatimTopicList(pastedTopicList, subjectName)
                    viewModel.uploadOfficialDocumentAndCommitDrafts(
                        docType = SyllabusDocType.TOPIC_LIST,
                        sourceLabel = sourceLabel,
                        fileUri = null,
                        documentName = "${subjectName.take(24)}_TopicList.txt",
                        extractionStatus = SyllabusExtractionStatus.VERIFIED,
                        previewText = pastedTopicList,
                        subjectId = subjectName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "subj" },
                        subjectName = subjectName,
                        draftNodes = nodes,
                        published = publishImmediately
                    )
                    pastedTopicList = ""
                },
                enabled = pastedTopicList.isNotBlank() && !state.isBusy,
                modifier = Modifier.testTag("admin_import_pasted_topics_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Pasted Verbatim Topics")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualSyllabusNodeCard(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    var subjectName by remember { mutableStateOf(state.examSubjects.firstOrNull()?.subjectName ?: "Community Medicine (PSM)") }
    var chapterTitle by remember { mutableStateOf("") }
    var topicTitle by remember { mutableStateOf("") }
    var subtopicTitle by remember { mutableStateOf("") }
    var difficulty by remember { mutableStateOf(SyllabusDifficulty.MODERATE) }
    var verified by remember { mutableStateOf(true) }
    var published by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add Single Official Topic Manually", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = subjectName,
                onValueChange = { subjectName = it },
                label = { Text("Subject") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = chapterTitle,
                onValueChange = { chapterTitle = it },
                label = { Text("Chapter / Unit Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = topicTitle,
                onValueChange = { topicTitle = it },
                label = { Text("Exact Syllabus Topic") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_manual_topic_input")
            )
            OutlinedTextField(
                value = subtopicTitle,
                onValueChange = { subtopicTitle = it },
                label = { Text("Subtopic (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SyllabusDifficulty.entries.forEach { d ->
                    FilterChip(selected = difficulty == d, onClick = { difficulty = d }, label = { Text(d.label) })
                }
            }
            Button(
                onClick = {
                    val sid = subjectName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "subj" }
                    viewModel.saveSyllabusNode(
                        existingNodeId = null,
                        subjectId = sid,
                        subjectName = subjectName,
                        chapterTitle = chapterTitle.ifBlank { "Unit 1" },
                        topicTitle = topicTitle,
                        subtopicTitle = subtopicTitle,
                        difficulty = difficulty,
                        estimatedMinutes = if (difficulty == SyllabusDifficulty.HIGH_YIELD) 60 else 45,
                        verified = verified,
                        published = published,
                        mappedTmQuestionIds = emptyList()
                    )
                    topicTitle = ""
                    subtopicTitle = ""
                },
                enabled = topicTitle.isNotBlank() && !state.isBusy,
                modifier = Modifier.testTag("admin_add_manual_node_button")
            ) {
                Text("Add Syllabus Topic")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyllabusNodeAdminRow(
    node: CollegeSyllabusNodeItem,
    viewModel: MedSignAdminViewModel
) {
    var editing by remember { mutableStateOf(false) }
    var editedTopic by remember(node.topicTitle) { mutableStateOf(node.topicTitle) }
    var editedChapter by remember(node.chapterTitle) { mutableStateOf(node.chapterTitle) }
    var editedSub by remember(node.subtopicTitle) { mutableStateOf(node.subtopicTitle) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${node.subjectName} • ${node.chapterTitle}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(node.topicTitle, style = MaterialTheme.typography.titleSmall)
                    if (node.subtopicTitle.isNotBlank()) {
                        Text("Subtopic: ${node.subtopicTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = { viewModel.deleteSyllabusNode(node.id) }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete topic")
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge(node.difficulty.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                StatusBadge("${node.mappedTmQuestionIds.size} TM Qs mapped", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                FilterChip(
                    selected = node.verified,
                    onClick = {
                        viewModel.saveSyllabusNode(
                            node.id, node.subjectId, node.subjectName, node.chapterTitle,
                            node.topicTitle, node.subtopicTitle, node.difficulty, node.estimatedMinutes,
                            !node.verified, node.published, node.mappedTmQuestionIds
                        )
                    },
                    label = { Text(if (node.verified) "Verified" else "Verify") },
                    leadingIcon = { Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = node.published,
                    onClick = {
                        viewModel.saveSyllabusNode(
                            node.id, node.subjectId, node.subjectName, node.chapterTitle,
                            node.topicTitle, node.subtopicTitle, node.difficulty, node.estimatedMinutes,
                            node.verified, !node.published, node.mappedTmQuestionIds
                        )
                    },
                    label = { Text(if (node.published) "Published" else "Unpublished") }
                )
                OutlinedButton(onClick = { editing = !editing }) {
                    Text(if (editing) "Close Edit" else "Edit Text")
                }
            }
            if (editing) {
                OutlinedTextField(value = editedChapter, onValueChange = { editedChapter = it }, label = { Text("Chapter") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = editedTopic, onValueChange = { editedTopic = it }, label = { Text("Topic") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = editedSub, onValueChange = { editedSub = it }, label = { Text("Subtopic") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    viewModel.saveSyllabusNode(
                        node.id, node.subjectId, node.subjectName, editedChapter, editedTopic, editedSub,
                        node.difficulty, node.estimatedMinutes, node.verified, node.published, node.mappedTmQuestionIds
                    )
                    editing = false
                }) {
                    Text("Save Corrected Text")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.adminMappingAndTestsContent(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    if (state.selectedCollege == null || state.selectedExam == null) {
        item {
            EmptyStateView(
                title = "Select College & Examination",
                message = "Choose an examination first to map official TM questions and build practice tests.",
                showIllustration = false
            )
        }
        return
    }

    item {
        TmQuestionMappingCard(state = state, viewModel = viewModel)
    }

    item {
        PracticeTestCreatorCard(state = state, viewModel = viewModel)
    }

    items(state.practiceTests, key = { it.id }) { test ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(test.title, style = MaterialTheme.typography.titleSmall)
                    StatusBadge(
                        if (test.published) "Published" else "Draft",
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = "${test.subjectName} • ${test.questionIds.size} TM Qs • ${test.durationMinutes} min • ${test.totalMarks} marks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TmQuestionMappingCard(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    var selectedNodeId by remember(state.syllabusNodes) { mutableStateOf(state.syllabusNodes.firstOrNull()?.id) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedNode = state.syllabusNodes.firstOrNull { it.id == selectedNodeId } ?: state.syllabusNodes.firstOrNull()

    val matchingQuestions = remember(state.tmQuestions, searchQuery, selectedNode) {
        val qLower = searchQuery.trim().lowercase()
        state.tmQuestions.filter { q ->
            if (qLower.isBlank()) {
                selectedNode == null || q.originalText.contains(selectedNode.topicTitle.take(10), ignoreCase = true) ||
                    q.starCount >= 5
            } else {
                q.originalText.lowercase().contains(qLower)
            }
        }.take(18)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Map Verbatim TM Question Bank (Read-Only Source)", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Maps existing LAQ/SAQ/Short Note TM questions to official college syllabus nodes without altering TM wording or star ratings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.syllabusNodes.isEmpty()) {
                Text("Add syllabus topics first in Syllabus & Docs.", style = MaterialTheme.typography.bodySmall)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.syllabusNodes.take(12).forEach { node ->
                        FilterChip(
                            selected = selectedNode?.id == node.id,
                            onClick = { selectedNodeId = node.id },
                            label = { Text("${node.topicTitle.take(26)} (${node.mappedTmQuestionIds.size})") }
                        )
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search TM Q-Bank (984 Qs) by keyword") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_tm_search_input")
                )
                selectedNode?.let { node ->
                    matchingQuestions.forEach { q ->
                        val mapped = q.id in node.mappedTmQuestionIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = mapped,
                                onCheckedChange = { viewModel.toggleQuestionMappingOnNode(node, q.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(q.originalText, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                Text(
                                    text = "${q.questionType.label} • ${q.originalStarMark ?: "${q.starCount}★"} • ${q.sourceType.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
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
private fun PracticeTestCreatorCard(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    var title by remember { mutableStateOf("") }
    var subjectName by remember { mutableStateOf(state.examSubjects.firstOrNull()?.subjectName ?: "Community Medicine (PSM)") }
    var durationMin by remember { mutableStateOf("60") }
    var totalMarks by remember { mutableStateOf("50") }
    var published by remember { mutableStateOf(true) }

    val mappedIds = remember(state.syllabusNodes) {
        state.syllabusNodes.flatMap { it.mappedTmQuestionIds }.distinct().take(40)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Create Examination Practice Test", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Practice Test Title") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = subjectName, onValueChange = { subjectName = it }, label = { Text("Subject") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = durationMin, onValueChange = { durationMin = it.filter(Char::isDigit) }, label = { Text("Duration (min)") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = totalMarks, onValueChange = { totalMarks = it.filter(Char::isDigit) }, label = { Text("Total Marks") }, modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Uses ${mappedIds.size} mapped TM Qs • Publish immediately", style = MaterialTheme.typography.bodySmall)
                Switch(checked = published, onCheckedChange = { published = it })
            }
            Button(
                onClick = {
                    val pool = if (mappedIds.isNotEmpty()) mappedIds else state.tmQuestions.take(10).map { it.id }
                    viewModel.createPracticeTest(
                        title = title,
                        subjectName = subjectName,
                        durationMinutes = durationMin.toIntOrNull() ?: 60,
                        totalMarks = totalMarks.toIntOrNull() ?: 50,
                        questionIds = pool,
                        published = published
                    )
                    title = ""
                },
                enabled = title.isNotBlank() && !state.isBusy
            ) {
                Text("Publish Practice Test")
            }
        }
    }
}

fun LazyListScope.adminStudentsAndProgressContent(
    state: AdminDashboardUiState,
    viewModel: MedSignAdminViewModel
) {
    val college = state.selectedCollege
    if (college == null) {
        item {
            EmptyStateView(
                title = "No College Selected",
                message = "Create a college first to assign students and track their preparation.",
                showIllustration = false
            )
        }
        return
    }

    item {
        var studentUid by remember { mutableStateOf("") }
        var studentEmail by remember { mutableStateOf("") }
        var studentName by remember { mutableStateOf("") }
        val defaultYearId = state.academicYears.firstOrNull()?.id ?: "year_3"
        val defaultBatchId = state.batches.firstOrNull()?.id ?: "batch_default"

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Enroll Student to ${college.shortCode}", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Students can copy their Firebase UID from Settings or join open-catalog colleges directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(value = studentUid, onValueChange = { studentUid = it }, label = { Text("Student Firebase UID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = studentName, onValueChange = { studentName = it }, label = { Text("Student Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = studentEmail, onValueChange = { studentEmail = it }, label = { Text("Student Google Email (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        viewModel.assignStudent(
                            studentUid = studentUid,
                            studentEmail = studentEmail,
                            studentName = studentName,
                            academicYearId = defaultYearId,
                            batchId = defaultBatchId,
                            assignedExamIds = state.examinations.map { it.id }
                        )
                        studentUid = ""
                        studentName = ""
                        studentEmail = ""
                    },
                    enabled = studentUid.isNotBlank() && !state.isBusy
                ) {
                    Text("Assign Student to College")
                }
            }
        }
    }

    item {
        Text(
            text = "Enrolled Student Preparation Progress (${state.studentProgress.size})",
            style = MaterialTheme.typography.titleMedium
        )
    }

    if (state.studentProgress.isEmpty()) {
        item {
            EmptyStateView(
                title = "No Student Progress Synced Yet",
                message = "Once enrolled students open College Exam Prep or submit handwritten answers, progress appears here in real time.",
                showIllustration = false
            )
        }
    } else {
        items(state.studentProgress, key = { it.studentUid }) { prog ->
            val topicPct = if (prog.totalTopicsCount > 0) {
                (prog.completedTopicsCount * 100) / prog.totalTopicsCount
            } else 0
            val progressFraction = if (prog.totalTopicsCount > 0) {
                (prog.completedTopicsCount.toFloat() / prog.totalTopicsCount.toFloat()).coerceIn(0f, 1f)
            } else 0f
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = prog.studentName.ifBlank { prog.studentUid },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(
                            text = "$topicPct% topics",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text(
                        text = "Topics: ${prog.completedTopicsCount}/${prog.totalTopicsCount} • Qs completed: ${prog.completedQuestionsCount} • Written answers: ${prog.writtenAnswersCount} • Study logged: ${prog.studyMinutesLogged} min",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
