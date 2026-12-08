package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.academic.AcademicDateUtils
import com.example.data.academic.FirestoreSheetBlobStore
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.UploadedSheetPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL

enum class AnswerPaperViewMode(val label: String) {
    ORIGINAL("Original Answer Paper"),
    EVALUATED("Evaluated Paper View")
}

private data class RenderedSheetState(
    val isLoading: Boolean = false,
    val bitmap: Bitmap? = null,
    val pdfTotalPages: Int = 0,
    val errorMessage: String? = null
)

/**
 * Reusable Answer Paper & Handwritten Sheet / PDF Viewer used across:
 * - Student Post-Test Review
 * - Parent Read-Only Post-Test Review
 * - Admin Evaluation Review & Approval Screen
 *
 * Preserves strict page order, renders both local/remote images and multi-page PDFs,
 * displays permanent SHA-256 integrity metadata, and toggles cleanly between
 * Original Submission and Evaluated Paper Overlay.
 */
@Composable
fun AnswerPaperSheetViewer(
    submission: AssessmentSubmission,
    questions: List<AssessmentQuestion>,
    hideProvisionalMarks: Boolean,
    showModeToggle: Boolean = true,
    initialMode: AnswerPaperViewMode = AnswerPaperViewMode.ORIGINAL,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var viewMode by remember(submission.id, initialMode) { mutableStateOf(initialMode) }

    // Merge top-level uploadedSheets + any question-level attachedPages in strict pageOrder
    val orderedSheets = remember(submission.id, submission.uploadedSheets, submission.answers) {
        val combined = buildList {
            addAll(submission.uploadedSheets)
            submission.answers.forEach { ans -> addAll(ans.attachedPages) }
        }
        val unique = linkedMapOf<String, UploadedSheetPage>()
        combined.sortedBy { it.pageOrder }.forEach { page ->
            val key = "${page.pageOrder}|${page.fileName}|${page.localUri}|${page.downloadUrl}"
            if (!unique.containsKey(key)) unique[key] = page
        }
        unique.values.toList()
    }

    var selectedSheetIndex by remember(submission.id, orderedSheets.size) { mutableIntStateOf(0) }
    var selectedPdfPageIndex by remember(submission.id, selectedSheetIndex) { mutableIntStateOf(0) }
    var fullScreenBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fullScreenTitle by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Integrity Lock Banner
        MedAsSurfaceCard(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Original Submission Permanently Preserved",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = buildString {
                            append("Submitted: ${submission.submittedAtEpochMs?.let { AcademicDateUtils.formatDateTime(it) } ?: "Recorded"}")
                            append(" • ${orderedSheets.size} sheet(s)")
                            if (submission.originalSubmissionChecksum.isNotBlank()) {
                                append(" • SHA-256: ${submission.originalSubmissionChecksum.take(12)}…")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Toggle between Original Answer Paper vs Evaluated Paper View
        if (showModeToggle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnswerPaperViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { viewMode = mode },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (mode == AnswerPaperViewMode.ORIGINAL) Icons.Filled.Visibility else Icons.Filled.FactCheck,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Uploaded Handwritten Sheets & PDFs Section
        MedAsSurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Uploaded Handwritten Sheets & PDFs",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (orderedSheets.isEmpty()) {
                            "No handwritten image or PDF sheet was attached to this submission."
                        } else {
                            "Preserved in original page order (${orderedSheets.size} file${if (orderedSheets.size == 1) "" else "s"})."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (orderedSheets.isNotEmpty()) {
                val safeIndex = selectedSheetIndex.coerceIn(0, orderedSheets.lastIndex)
                val activeSheet = orderedSheets[safeIndex]

                // Page selector strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orderedSheets.forEachIndexed { index, sheet ->
                        val isPdf = sheet.mimeType.contains("pdf", ignoreCase = true) ||
                            sheet.fileName.endsWith(".pdf", ignoreCase = true)
                        FilterChip(
                            selected = index == safeIndex,
                            onClick = {
                                selectedSheetIndex = index
                                selectedPdfPageIndex = 0
                            },
                            label = {
                                Text(
                                    text = "Page ${sheet.pageOrder} • ${if (isPdf) "PDF" else "IMG"}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isPdf) Icons.Filled.PictureAsPdf else Icons.Filled.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                // Active sheet metadata
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeSheet.fileName.ifBlank { "Answer Sheet #${activeSheet.pageOrder}" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("Order #${activeSheet.pageOrder} • ${activeSheet.mimeType.ifBlank { "application/octet-stream" }}")
                                if (activeSheet.sha256Checksum.isNotBlank()) {
                                    append(" • Hash ${activeSheet.sha256Checksum.take(10)}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Render active sheet bitmap (image or PDF page)
                var renderState by remember(activeSheet, selectedPdfPageIndex) {
                    mutableStateOf(RenderedSheetState(isLoading = true))
                }

                LaunchedEffect(submission.id, activeSheet, selectedPdfPageIndex) {
                    renderState = RenderedSheetState(isLoading = true)
                    renderState = loadSheetBitmap(context, submission.id, activeSheet, selectedPdfPageIndex)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 380.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        renderState.isLoading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                Text(
                                    text = "Rendering original sheet...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        renderState.bitmap != null -> {
                            val bmp = renderState.bitmap!!
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        fullScreenBitmap = bmp
                                        fullScreenTitle = "Page ${activeSheet.pageOrder}: ${activeSheet.fileName}"
                                    }
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Uploaded answer sheet ${activeSheet.fileName}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 220.dp, max = 370.dp)
                                        .padding(6.dp)
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ZoomIn,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Tap to inspect full screen",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = renderState.errorMessage ?: "Original file recorded on another device or offline storage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (activeSheet.storagePath.isNotBlank()) {
                                    Text(
                                        text = "Archive path: ${activeSheet.storagePath}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Multi-page PDF controls if applicable
                if (renderState.pdfTotalPages > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { if (selectedPdfPageIndex > 0) selectedPdfPageIndex-- },
                            enabled = selectedPdfPageIndex > 0
                        ) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Prev PDF Page")
                        }
                        Text(
                            text = "PDF Page ${selectedPdfPageIndex + 1} of ${renderState.pdfTotalPages}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = {
                                if (selectedPdfPageIndex < renderState.pdfTotalPages - 1) selectedPdfPageIndex++
                            },
                            enabled = selectedPdfPageIndex < renderState.pdfTotalPages - 1
                        ) {
                            Text("Next PDF Page")
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Typed Answers & Evaluated Paper Overlay (Per-Question)
        val answersByQ = remember(submission.answers) { submission.answers.associateBy { it.questionId } }
        val aiByQ = remember(submission.aiEvaluation) {
            submission.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
        }
        val overrideByQ = remember(submission.adminReview) {
            submission.adminReview?.questionOverrides?.associateBy { it.questionId }.orEmpty()
        }

        MedAsSurfaceCard {
            Text(
                text = if (viewMode == AnswerPaperViewMode.ORIGINAL) {
                    "Original Submitted Answers (Verbatim)"
                } else {
                    "Evaluated Answer Paper & Annotations"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (viewMode == AnswerPaperViewMode.ORIGINAL) {
                    "Exact student response preserved at submission time."
                } else {
                    "Question-by-question evaluated script with OCR verification, unreadable flags, and official annotations."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val questionList = if (questions.isNotEmpty()) {
                questions
            } else {
                // Fallback if question definitions are unavailable locally
                submission.answers.mapIndexed { idx, ans ->
                    AssessmentQuestion(
                        id = ans.questionId,
                        questionText = aiByQ[ans.questionId]?.questionText?.ifBlank { "Question ${idx + 1}" }
                            ?: "Question ${idx + 1}",
                        subjectName = submission.subjectName,
                        maxMarks = aiByQ[ans.questionId]?.maxMarks?.toInt()?.coerceAtLeast(1) ?: 5
                    )
                }
            }

            if (questionList.isEmpty()) {
                Text(
                    text = "No question responses recorded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                questionList.forEachIndexed { idx, q ->
                    val ans = answersByQ[q.id]
                    val qAi = aiByQ[q.id]
                    val qOv = overrideByQ[q.id]
                    val displayMarks: Double? = when {
                        qOv != null -> qOv.finalApprovedMarks
                        !hideProvisionalMarks && qAi != null -> qAi.aiMarksAwarded
                        submission.isPublishedToStudent && qAi != null -> qAi.aiMarksAwarded
                        else -> null
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Q${idx + 1} • ${q.topicTitle.ifBlank { q.subjectName }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = q.questionText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (viewMode == AnswerPaperViewMode.EVALUATED && displayMarks != null) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${formatMarks(displayMarks)} / ${q.maxMarks}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // Student's verbatim typed answer
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Student's Original Written Answer",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val typed = ans?.typedAnswer?.trim().orEmpty()
                                Text(
                                    text = typed.ifBlank { "(No typed text — see uploaded handwritten sheet / PDF above)" },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (!ans?.attachedPages.isNullOrEmpty()) {
                                    Text(
                                        text = "Attached sheets: ${ans!!.attachedPages.joinToString { "Page ${it.pageOrder} (${it.fileName})" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Evaluated Paper Annotations Overlay
                        if (viewMode == AnswerPaperViewMode.EVALUATED && qAi != null) {
                            if (qAi.extractedHandwrittenText.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "OCR Extracted Handwritten Text (Exact Transcription)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = qAi.extractedHandwrittenText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }

                            if (qAi.unreadableFlags.isNotEmpty() || qAi.needsClearerImage) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = buildString {
                                                append("Unreadable / Ambiguous Handwriting Flagged: ")
                                                append(
                                                    qAi.unreadableFlags.ifEmpty {
                                                        listOf("Clearer answer sheet image recommended for manual Admin inspection.")
                                                    }.joinToString("; ")
                                                )
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            if (qAi.deductionExplanation.isNotBlank()) {
                                Text(
                                    text = "Evaluation Basis: ${qAi.deductionExplanation}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (!qOv?.adminRemarks.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = "Examiner / Admin Annotation",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = qOv!!.adminRemarks,
                                            style = MaterialTheme.typography.bodySmall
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

    // Full-screen zoomable sheet inspection dialog
    val previewBmp = fullScreenBitmap
    if (previewBmp != null) {
        Dialog(
            onDismissRequest = { fullScreenBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = fullScreenTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { fullScreenBitmap = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close sheet inspection")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 320.dp, max = 560.dp)
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = fullScreenTitle,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private suspend fun loadSheetBitmap(
    context: Context,
    submissionId: String,
    sheet: UploadedSheetPage,
    pdfPageIndex: Int
): RenderedSheetState = withContext(Dispatchers.IO) {
    val isPdf = sheet.mimeType.contains("pdf", ignoreCase = true) ||
        sheet.fileName.endsWith(".pdf", ignoreCase = true)

    runCatching {
        if (isPdf) {
            renderPdfPage(context, submissionId, sheet, pdfPageIndex)
        } else {
            renderImageSheet(context, submissionId, sheet)
        }
    }.getOrElse { err ->
        RenderedSheetState(
            isLoading = false,
            bitmap = null,
            errorMessage = "Could not render ${sheet.fileName.ifBlank { "sheet" }}: ${err.message ?: "unavailable locally"}"
        )
    }
}

private suspend fun renderImageSheet(
    context: Context,
    submissionId: String,
    sheet: UploadedSheetPage
): RenderedSheetState {
    val bytes = readSheetBytes(context, submissionId, sheet)?.first
        ?: return RenderedSheetState(
            errorMessage = "Original image file (${sheet.fileName}) is syncing from student device. Ask student to tap 'Re-Sync with Admin Portal' on their phone."
        )

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 1600 || bounds.outHeight / sampleSize > 1600) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        ?: return RenderedSheetState(errorMessage = "Unsupported image format for ${sheet.fileName}.")

    return RenderedSheetState(isLoading = false, bitmap = bmp)
}

private suspend fun renderPdfPage(
    context: Context,
    submissionId: String,
    sheet: UploadedSheetPage,
    pageIndex: Int
): RenderedSheetState {
    var tempFile: File? = null
    val pfd: ParcelFileDescriptor? = when {
        sheet.localUri.isNotBlank() -> {
            val uri = Uri.parse(sheet.localUri)
            if (uri.scheme == "file" && uri.path != null) {
                val f = File(uri.path!!)
                if (f.exists()) ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY) else null
            } else {
                runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            }
        }
        else -> null
    } ?: run {
        val loaded = readSheetBytes(context, submissionId, sheet) ?: return RenderedSheetState(
            errorMessage = "Original PDF (${sheet.fileName}) is syncing from student device. Ask student to tap 'Re-Sync with Admin Portal'."
        )
        val (bytes, mime) = loaded
        if (mime.startsWith("image/")) {
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return RenderedSheetState(errorMessage = "Could not decode preview image for ${sheet.fileName}.")
            return RenderedSheetState(isLoading = false, bitmap = bmp, pdfTotalPages = 1)
        }
        tempFile = File.createTempFile("medas_sheet_", ".pdf", context.cacheDir).also { file ->
            FileOutputStream(file).use { it.write(bytes) }
        }
        ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    if (pfd == null) {
        return RenderedSheetState(errorMessage = "PDF file could not be opened.")
    }

    return try {
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount
                if (count <= 0) {
                    RenderedSheetState(errorMessage = "PDF contains 0 pages.")
                } else {
                    val safeIdx = pageIndex.coerceIn(0, count - 1)
                    renderer.openPage(safeIdx).use { page ->
                        val scale = (1080f / page.width.coerceAtLeast(1)).coerceIn(1f, 2f)
                        val width = (page.width * scale).toInt().coerceAtLeast(320)
                        val height = (page.height * scale).toInt().coerceAtLeast(320)
                        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        RenderedSheetState(
                            isLoading = false,
                            bitmap = bmp,
                            pdfTotalPages = count
                        )
                    }
                }
            }
        }
    } finally {
        tempFile?.delete()
    }
}

private suspend fun readSheetBytes(
    context: Context,
    submissionId: String,
    sheet: UploadedSheetPage
): Pair<ByteArray, String>? {
    if (sheet.localUri.isNotBlank()) {
        val uri = Uri.parse(sheet.localUri)
        val localBytes = runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                val f = File(uri.path!!)
                if (f.exists()) f.readBytes() else null
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
        }.getOrNull()
        if (localBytes != null && localBytes.isNotEmpty()) {
            return localBytes to sheet.mimeType.ifBlank { "image/jpeg" }
        }
    }
    if (submissionId.isNotBlank()) {
        val blob = FirestoreSheetBlobStore.fetchSheetBlobBytes(context, submissionId, sheet)
        if (blob != null) return blob
    }
    if (sheet.downloadUrl.startsWith("https://")) {
        val remote = runCatching {
            URL(sheet.downloadUrl).openStream().use { it.readBytes() }
        }.getOrNull()
        if (remote != null && remote.isNotEmpty()) {
            return remote to sheet.mimeType.ifBlank { "image/jpeg" }
        }
    }
    return null
}
