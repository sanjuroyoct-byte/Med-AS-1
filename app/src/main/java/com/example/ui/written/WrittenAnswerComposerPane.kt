package com.example.ui.written

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrittenAnswerComposerPane(
    state: MyWrittenAnswersUiState,
    viewModel: MyWrittenAnswersViewModel,
    onCameraPermissionDenied: () -> Unit
) {
    val context = LocalContext.current
    val comp = state.composer
    var questionSearch by remember { mutableStateOf("") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showSubmitConfirm by remember { mutableStateOf(false) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.addPageUris(listOf(uri))
        }
        pendingCameraUri = null
    }

    fun launchCamera() {
        val dir = File(context.filesDir, "camera_captures").apply { mkdirs() }
        val file = File(dir, "ans_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera() else onCameraPermissionDenied()
    }

    val multiGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addPageUris(uris)
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.addPageUris(listOf(uri))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (comp.editingSubmissionId != null) "Edit Written Answer Draft" else "Upload Handwritten Answer Sheet",
                    style = MaterialTheme.typography.titleMedium
                )
                if (comp.editingSubmissionId != null) {
                    TextButton(onClick = viewModel::resetComposer) { Text("New Answer") }
                }
            }

            if (state.colleges.isEmpty()) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No college is linked to your account yet. Open 'College Exam Prep' to join an open college or share your UID with your MED SIGN Admin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                Text("Select College & Examination", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.colleges.forEach { col ->
                        FilterChip(
                            selected = comp.selectedCollegeId == col.id,
                            onClick = { viewModel.selectCollege(col.id) },
                            label = { Text(col.shortCode) }
                        )
                    }
                }
                if (state.examsInSelectedCollege.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.examsInSelectedCollege.forEach { exam ->
                            FilterChip(
                                selected = comp.selectedExamId == exam.id,
                                onClick = { viewModel.selectExam(exam.id) },
                                label = { Text("${exam.examType.label}: ${exam.title}") }
                            )
                        }
                    }
                }
            }

            // Question Picker / Selected Question Display
            if (comp.selectedQuestionText.isNotBlank()) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${comp.selectedSubjectName} • ${comp.selectedQuestionType} (${comp.maxMarks} Marks)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(comp.selectedQuestionText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }

            OutlinedTextField(
                value = questionSearch,
                onValueChange = { questionSearch = it },
                label = { Text("Pick / Change Question (Search 984 TM Questions)") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("written_question_search_input")
            )

            val filteredQs = remember(state.tmQuestions, questionSearch) {
                val query = questionSearch.trim().lowercase()
                if (query.isBlank()) {
                    state.tmQuestions.filter { it.starCount >= 5 }.take(4)
                } else {
                    state.tmQuestions.filter { it.originalText.lowercase().contains(query) }.take(6)
                }
            }
            if (questionSearch.isNotBlank() || comp.selectedQuestionText.isBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    filteredQs.forEach { q ->
                        OutlinedButton(
                            onClick = {
                                viewModel.selectQuestion(q)
                                questionSearch = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${q.questionType.label}: ${q.originalText.take(85)}",
                                maxLines = 2,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Upload Sources Row
            Text("Attach Handwritten Answer Pages (${comp.pages.size}/25)", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) launchCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.testTag("written_camera_button")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Take Photo")
                }
                OutlinedButton(
                    onClick = {
                        multiGalleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("written_gallery_button")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gallery Pages")
                }
                OutlinedButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.testTag("written_pdf_button")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload PDF")
                }
            }

            // Page Reorder & Preview Carousel
            if (comp.pages.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(comp.pages, key = { idx, p -> "${idx}_${p.localUriString}_${p.fileName}" }) { idx, page ->
                        Card(
                            shape = MaterialTheme.shapes.small,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(modifier = Modifier.padding(8.dp).width(156.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Page ${idx + 1}", style = MaterialTheme.typography.labelLarge)
                                    IconButton(onClick = { viewModel.removePage(idx) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete page ${idx + 1}", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (page.mimeType == "application/pdf") {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = page.fileName, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(page.fileName, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                } else {
                                    AsyncImage(
                                        model = page.localUriString.ifBlank { page.downloadUrl },
                                        contentDescription = "Handwritten page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.small)
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    IconButton(onClick = { viewModel.movePage(idx, -1) }, enabled = idx > 0, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move earlier", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { viewModel.movePage(idx, 1) }, enabled = idx < comp.pages.lastIndex, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move later", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = comp.studentNotes,
                onValueChange = viewModel::updateStudentNotes,
                label = { Text("Notes for Faculty Evaluator (Optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            // Optional AI Handwriting Pre-Check (Strictly Advisory)
            OutlinedButton(
                onClick = viewModel::runOptionalAiFeedback,
                enabled = !state.isRunningAi && comp.pages.isNotEmpty() && comp.selectedQuestionText.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("written_ai_precheck_button")
            ) {
                if (state.isRunningAi) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.isRunningAi) "Analyzing Handwriting..." else "Optional AI Handwriting Feedback (Advisory Only)")
            }

            comp.aiEvaluation?.let { ai ->
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("AI Pre-Check (Suggestion Only — Not Official Marks)", style = MaterialTheme.typography.labelLarge)
                        Text(ai.disclaimer, style = MaterialTheme.typography.labelSmall)
                        Text("Indicative AI Readiness: ${ai.suggestedIndicativeScore}%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        if (ai.missingPoints.isNotEmpty()) {
                            Text("Missing Points Suggested: ${ai.missingPoints.joinToString("; ")}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (ai.suggestions.isNotEmpty()) {
                            Text("Tips: ${ai.suggestions.joinToString("; ")}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Draft vs Confirm Submit
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.saveOrSubmit(submitForEvaluation = false) },
                    enabled = !state.isSavingOrSubmitting && state.activeCollege != null,
                    modifier = Modifier.weight(1f).testTag("written_save_draft_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Draft")
                }
                Button(
                    onClick = { showSubmitConfirm = true },
                    enabled = !state.isSavingOrSubmitting && state.activeCollege != null && comp.pages.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("written_submit_answer_button")
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Submit Answer")
                }
            }
        }
    }

    if (showSubmitConfirm) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            title = { Text("Submit Handwritten Answer?") },
            text = {
                Text("Submit ${comp.pages.size} page(s) for faculty evaluation under ${state.activeCollege?.name ?: "your college"}? Once submitted, pages cannot be modified unless faculty returns it for revision.")
            },
            confirmButton = {
                Button(onClick = {
                    showSubmitConfirm = false
                    viewModel.saveOrSubmit(submitForEvaluation = true)
                }) {
                    Text("Confirm Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
