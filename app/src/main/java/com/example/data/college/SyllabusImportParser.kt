package com.example.data.college

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.domain.model.SyllabusDifficulty
import com.example.domain.model.SyllabusDocType
import com.example.domain.model.SyllabusExtractionStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream

@Serializable
data class ParsedSyllabusDraftNode(
    val chapterTitle: String,
    val topicTitle: String,
    val subtopicTitle: String = "",
    val difficulty: String = "MODERATE",
    val estimatedMinutes: Int = 45
)

@Serializable
private data class ExtractedSyllabusEnvelope(
    val status: String = "NEEDS_REVIEW",
    val circularSummary: String = "",
    val extractedPreviewText: String = "",
    val nodes: List<ParsedSyllabusDraftNode> = emptyList()
)

data class SyllabusExtractionResult(
    val documentName: String,
    val extractionStatus: SyllabusExtractionStatus,
    val circularSummary: String,
    val extractedPreviewText: String,
    val draftNodes: List<ParsedSyllabusDraftNode>,
    val warningMessage: String? = null
)

class SyllabusImportParser(
    private val context: Context?
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "status" to Schema.enumeration(
                values = listOf("VERIFIED", "NEEDS_REVIEW", "INCOMPLETE_SCANNED")
            ),
            "circularSummary" to Schema.string(
                description = "Verbatim dates/instructions if this is a circular or timetable; concise summary if syllabus."
            ),
            "extractedPreviewText" to Schema.string(
                description = "Verbatim extracted text lines from the document without paraphrasing or inventing topics."
            ),
            "nodes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "chapterTitle" to Schema.string(),
                        "topicTitle" to Schema.string(),
                        "subtopicTitle" to Schema.string(),
                        "difficulty" to Schema.enumeration(values = listOf("EASY", "MODERATE", "HIGH_YIELD")),
                        "estimatedMinutes" to Schema.integer()
                    ),
                    optionalProperties = listOf("subtopicTitle")
                )
            )
        ),
        optionalProperties = listOf("circularSummary", "nodes")
    )

    suspend fun extractFromUri(
        uri: Uri,
        docType: SyllabusDocType,
        defaultSubjectName: String,
        useAiExtractionForPdf: Boolean = true
    ): Result<SyllabusExtractionResult> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext Result.failure(
            IllegalStateException("Android context unavailable to read the selected file.")
        )
        runCatching {
            val mimeType = appContext.contentResolver.getType(uri).orEmpty()
            val fileName = resolveDisplayName(appContext, uri) ?: "Official_Document"

            if (mimeType.startsWith("text/") || fileName.endsWith(".txt", ignoreCase = true) ||
                fileName.endsWith(".csv", ignoreCase = true)
            ) {
                val rawText = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.isEmpty()) throw IllegalArgumentException("Selected text file is empty.")
                    if (bytes.size > MAX_DOC_BYTES) throw IllegalArgumentException("Document exceeds 15 MB limit.")
                    bytes.toString(Charsets.UTF_8)
                } ?: throw IllegalStateException("Could not read text document.")

                val nodes = parseVerbatimTopicList(rawText, defaultChapter = defaultSubjectName)
                val status = if (nodes.isNotEmpty()) SyllabusExtractionStatus.NEEDS_REVIEW else SyllabusExtractionStatus.INCOMPLETE_SCANNED
                return@runCatching SyllabusExtractionResult(
                    documentName = fileName,
                    extractionStatus = status,
                    circularSummary = if (docType == SyllabusDocType.CIRCULAR) rawText.take(1500) else "",
                    extractedPreviewText = rawText.take(15_000),
                    draftNodes = nodes,
                    warningMessage = if (nodes.isEmpty()) {
                        "No clear topics detected. Review extracted text and add topics manually."
                    } else null
                )
            }

            if (mimeType == "application/pdf" || fileName.endsWith(".pdf", ignoreCase = true)) {
                return@runCatching extractFromPdfUri(
                    context = appContext,
                    uri = uri,
                    fileName = fileName,
                    docType = docType,
                    defaultSubjectName = defaultSubjectName,
                    useAiExtraction = useAiExtractionForPdf
                )
            }

            if (mimeType.startsWith("image/")) {
                val bytes = readLimitedBytes(appContext, uri)
                return@runCatching extractFromImageOrPdfBytes(
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes,
                    docType = docType,
                    defaultSubjectName = defaultSubjectName,
                    useAiExtraction = useAiExtractionForPdf
                )
            }

            throw IllegalArgumentException(
                "Unsupported file format ($mimeType). Upload a PDF, text list (.txt), or document image."
            )
        }
    }

    private suspend fun extractFromPdfUri(
        context: Context,
        uri: Uri,
        fileName: String,
        docType: SyllabusDocType,
        defaultSubjectName: String,
        useAiExtraction: Boolean
    ): SyllabusExtractionResult {
        val pageCount = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            } ?: 0
        }.getOrDefault(0)

        if (pageCount <= 0) {
            return SyllabusExtractionResult(
                documentName = fileName,
                extractionStatus = SyllabusExtractionStatus.INVALID_FILE,
                circularSummary = "",
                extractedPreviewText = "",
                draftNodes = emptyList(),
                warningMessage = "PDF could not be opened or contains 0 pages. Verify the file is not corrupted or password-locked."
            )
        }

        val bytes = readLimitedBytes(context, uri)
        if (!useAiExtraction) {
            return SyllabusExtractionResult(
                documentName = fileName,
                extractionStatus = SyllabusExtractionStatus.INCOMPLETE_SCANNED,
                circularSummary = "",
                extractedPreviewText = "PDF ($pageCount pages) uploaded. Enable AI extraction or enter verbatim chapters/topics manually below.",
                draftNodes = emptyList(),
                warningMessage = "Automatic OCR skipped. Verify or enter syllabus topics manually to avoid missing or altered wording."
            )
        }

        return extractFromImageOrPdfBytes(
            fileName = fileName,
            mimeType = "application/pdf",
            bytes = bytes,
            docType = docType,
            defaultSubjectName = defaultSubjectName,
            useAiExtraction = true
        )
    }

    private suspend fun extractFromImageOrPdfBytes(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        docType: SyllabusDocType,
        defaultSubjectName: String,
        useAiExtraction: Boolean
    ): SyllabusExtractionResult {
        if (!useAiExtraction) {
            return SyllabusExtractionResult(
                documentName = fileName,
                extractionStatus = SyllabusExtractionStatus.INCOMPLETE_SCANNED,
                circularSummary = "",
                extractedPreviewText = "Document uploaded. Manual transcription or verification required.",
                draftNodes = emptyList(),
                warningMessage = "Scanned image uploaded without AI OCR. Enter topics manually."
            )
        }

        return try {
            com.example.data.ai.ensureAppCheckReadyForAi(context, forceRefresh = false)
            val prompt = buildString {
                appendLine("You are extracting an official Indian medical college ($defaultSubjectName) ${docType.label}.")
                appendLine("CRITICAL INTEGRITY RULES:")
                appendLine("1. Preserve exact verbatim syllabus wording from the document.")
                appendLine("2. NEVER invent, guess, or add topics that are not clearly written in the document.")
                appendLine("3. If text is blurry, cut off, or partially scanned, set status = 'INCOMPLETE_SCANNED' and extract ONLY what is readable.")
                appendLine("4. Structure readable syllabus lines into Chapter -> Topic -> optional Subtopic. Preserve numbering/terminology verbatim.")
            }
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = extractionSchema
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                }
            )
            val input = content(role = "user") {
                inlineData(bytes, mimeType)
                text(prompt)
            }
            val raw = withTimeout(40_000L) {
                val sb = StringBuilder()
                model.generateContentStream(input).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString()
            }
            val parsed = json.decodeFromString(ExtractedSyllabusEnvelope.serializer(), raw)
            val status = SyllabusExtractionStatus.fromRaw(parsed.status)
            SyllabusExtractionResult(
                documentName = fileName,
                extractionStatus = if (parsed.nodes.isEmpty() && status == SyllabusExtractionStatus.VERIFIED) {
                    SyllabusExtractionStatus.INCOMPLETE_SCANNED
                } else {
                    status
                },
                circularSummary = parsed.circularSummary.trim(),
                extractedPreviewText = parsed.extractedPreviewText.trim().take(15_000),
                draftNodes = parsed.nodes.map {
                    it.copy(
                        chapterTitle = it.chapterTitle.trim().ifBlank { defaultSubjectName },
                        topicTitle = it.topicTitle.trim(),
                        subtopicTitle = it.subtopicTitle.trim(),
                        estimatedMinutes = it.estimatedMinutes.coerceIn(15, 240)
                    )
                }.filter { it.topicTitle.isNotBlank() },
                warningMessage = if (status == SyllabusExtractionStatus.INCOMPLETE_SCANNED) {
                    "Document appears scanned or partially legible. Review and edit every extracted topic before publishing."
                } else null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI verbatim syllabus extraction failed; falling back to manual review", e)
            SyllabusExtractionResult(
                documentName = fileName,
                extractionStatus = SyllabusExtractionStatus.INCOMPLETE_SCANNED,
                circularSummary = "",
                extractedPreviewText = "",
                draftNodes = emptyList(),
                warningMessage = "Automatic extraction unavailable (${e.localizedMessage ?: "error"}). Original document can still be saved and topics entered manually."
            )
        }
    }

    private fun readLimitedBytes(context: Context, uri: Uri): ByteArray {
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArray(16 * 1024)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_DOC_BYTES) {
                    throw IllegalArgumentException("Document exceeds 15 MB limit.")
                }
                out.write(buffer, 0, read)
            }
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) throw IllegalArgumentException("Selected file is empty.")
            bytes
        } ?: throw IllegalStateException("Unable to read selected document.")
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    companion object {
        private const val TAG = "SyllabusImportParser"
        const val MAX_DOC_BYTES = 15 * 1024 * 1024

        /**
         * Parses verbatim official syllabus lines without altering or inventing topics.
         * Supports hierarchical patterns:
         *  - "Chapter: ..." / "## ..." / "UNIT ..." -> updates current chapter
         *  - "- ..." or "1. ..." -> creates topic (split on " -> " or ": " for optional subtopic)
         */
        fun parseVerbatimTopicList(
            rawText: String,
            defaultChapter: String = "Official Syllabus"
        ): List<ParsedSyllabusDraftNode> {
            val results = mutableListOf<ParsedSyllabusDraftNode>()
            var currentChapter = defaultChapter.trim().ifBlank { "Official Syllabus" }

            rawText.lineSequence().forEach { rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.isBlank()) return@forEach

                val isChapterHeader = trimmed.startsWith("#") ||
                    trimmed.startsWith("UNIT ", ignoreCase = true) ||
                    trimmed.startsWith("CHAPTER ", ignoreCase = true) ||
                    trimmed.startsWith("MODULE ", ignoreCase = true) ||
                    (trimmed.endsWith(":") && trimmed.length <= 90 && !trimmed.contains(" - "))

                if (isChapterHeader) {
                    val cleanedChapter = trimmed
                        .removePrefix("##")
                        .removePrefix("#")
                        .removeSuffix(":")
                        .trim()
                    if (cleanedChapter.isNotBlank()) {
                        currentChapter = cleanedChapter
                    }
                    return@forEach
                }

                val isSubtopic = rawLine.startsWith("  ") || rawLine.startsWith("\t")
                val cleanedTopic = trimmed
                    .removePrefix("•")
                    .removePrefix("-")
                    .removePrefix("*")
                    .trim()
                if (cleanedTopic.isBlank()) return@forEach

                if (isSubtopic && results.isNotEmpty() && results.last().subtopicTitle.isBlank()) {
                    val prev = results.removeAt(results.lastIndex)
                    results.add(prev.copy(subtopicTitle = cleanedTopic))
                } else {
                    val parts = cleanedTopic.split("->", limit = 2)
                    val topicTitle = parts[0].trim()
                    val subtopicTitle = parts.getOrNull(1)?.trim().orEmpty()
                    val difficulty = when {
                        "*" in topicTitle || "MUST KNOW" in topicTitle.uppercase() ->
                            SyllabusDifficulty.HIGH_YIELD.name
                        else -> SyllabusDifficulty.MODERATE.name
                    }
                    results.add(
                        ParsedSyllabusDraftNode(
                            chapterTitle = currentChapter,
                            topicTitle = topicTitle,
                            subtopicTitle = subtopicTitle,
                            difficulty = difficulty,
                            estimatedMinutes = if (difficulty == SyllabusDifficulty.HIGH_YIELD.name) 60 else 45
                        )
                    )
                }
            }
            return results
        }
    }
}
