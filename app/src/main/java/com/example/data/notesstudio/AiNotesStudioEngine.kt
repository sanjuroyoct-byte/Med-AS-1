package com.example.data.notesstudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.domain.model.ActiveRecallPrompt
import com.example.domain.model.AiFlashcardCategory
import com.example.domain.model.AiNotesStudioCostAndLimitsInfo
import com.example.domain.model.ExamMarkPattern
import com.example.domain.model.ExamOrientedNotesBundle
import com.example.domain.model.MarkWiseExamAnswer
import com.example.domain.model.NotePageAsset
import com.example.domain.model.OcrDiagramCallout
import com.example.domain.model.OcrExtractionPayload
import com.example.domain.model.OcrTableBlock
import com.example.domain.model.OcrUnclearSection
import com.example.domain.model.StructuredNoteSection
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "AiNotesStudioEngine"

@Serializable
data class GeneratedFlashcardDraft(
    val category: String = "QA_CARD",
    val frontQuestion: String,
    val backAnswer: String,
    val sourcePageRef: Int? = null,
    val uploadedSourceBasis: String = "",
    val isAiSupplementary: Boolean = false
)

@Serializable
private data class GeneratedFlashcardsEnvelope(
    val flashcards: List<GeneratedFlashcardDraft> = emptyList()
)

interface AiNotesStudioBackend {
    suspend fun extractOcr(
        pages: List<NotePageAsset>,
        mbbsYearLabel: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String
    ): Result<OcrExtractionPayload>

    suspend fun generateExamNotes(
        verifiedOcr: OcrExtractionPayload,
        mbbsYearLabel: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        markPatterns: List<Int>,
        totalPages: Int
    ): Result<ExamOrientedNotesBundle>

    suspend fun generateFlashcards(
        verifiedOcr: OcrExtractionPayload,
        examNotes: ExamOrientedNotesBundle,
        subjectName: String,
        chapterTitle: String,
        topicTitle: String
    ): Result<List<GeneratedFlashcardDraft>>
}

/**
 * Free-tier Gemini Vision/OCR & MBBS Exam Notes generation engine using Firebase AI Logic
 * (`gemini-4-hydrogen` primary + `gemini-3.1-flash-lite` fallback).
 * Strictly enforces payload limits, zero guessing on unclear handwriting, and source vs. AI separation.
 */
class AiNotesStudioEngine(
    private val context: Context?
) : AiNotesStudioBackend {

    val costAndLimitsInfo = AiNotesStudioCostAndLimitsInfo()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val ocrSchema = Schema.obj(
        properties = mapOf(
            "extractedFullText" to Schema.string(
                description = "Verbatim multi-page OCR text prefixed with [Page N]. Mark any unreadable text explicitly as [UNREADABLE] without guessing."
            ),
            "recognizedHeadings" to Schema.array(items = Schema.string()),
            "recognizedFormulas" to Schema.array(items = Schema.string()),
            "medicalTerminology" to Schema.array(items = Schema.string()),
            "extractedTables" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "pageNumber" to Schema.integer(),
                        "headers" to Schema.array(items = Schema.string()),
                        "rows" to Schema.array(items = Schema.array(items = Schema.string()))
                    )
                )
            ),
            "extractedDiagrams" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "diagramTitle" to Schema.string(),
                        "pageNumber" to Schema.integer(),
                        "labels" to Schema.array(items = Schema.string()),
                        "explanation" to Schema.string(),
                        "needsManualReview" to Schema.boolean()
                    )
                )
            ),
            "unclearSections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "pageNumber" to Schema.integer(),
                        "locationHint" to Schema.string(),
                        "rawSnippet" to Schema.string(),
                        "reason" to Schema.string()
                    )
                )
            ),
            "qualityWarnings" to Schema.array(items = Schema.string())
        ),
        optionalProperties = listOf(
            "recognizedFormulas",
            "extractedTables",
            "extractedDiagrams",
            "unclearSections",
            "qualityWarnings"
        )
    )

    private val examNotesSchema = Schema.obj(
        properties = mapOf(
            "topicSummary" to Schema.string(),
            "sections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sectionKey" to Schema.enumeration(
                            values = listOf(
                                "DEFINITION",
                                "CLASSIFICATION",
                                "ETIOLOGY",
                                "PATHOGENESIS",
                                "CLINICAL_FEATURES",
                                "INVESTIGATIONS_LAB",
                                "TREATMENT_MANAGEMENT",
                                "COMPLICATIONS",
                                "DIAGRAMS_TABLES",
                                "CLINICAL_CORRELATIONS"
                            )
                        ),
                        "title" to Schema.string(),
                        "uploadedSourcePoints" to Schema.array(
                            items = Schema.string(),
                            description = "Points directly extracted from the admin-verified uploaded notes only."
                        ),
                        "supplementaryAiExplanations" to Schema.array(
                            items = Schema.string(),
                            description = "Clearly separated supplementary MBBS academic clarifications (never fabricated citations or fake exam trends)."
                        ),
                        "sourcePageRefs" to Schema.array(items = Schema.integer()),
                        "clinicalCorrelation" to Schema.string(),
                        "flaggedForManualReview" to Schema.boolean(),
                        "reviewFlagReason" to Schema.string()
                    ),
                    optionalProperties = listOf(
                        "supplementaryAiExplanations",
                        "sourcePageRefs",
                        "clinicalCorrelation",
                        "reviewFlagReason"
                    )
                )
            ),
            "markWiseAnswers" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "marks" to Schema.integer(),
                        "questionPrompt" to Schema.string(),
                        "openingStatement" to Schema.string(),
                        "uploadedSourcePoints" to Schema.array(items = Schema.string()),
                        "supplementaryExamPoints" to Schema.array(items = Schema.string()),
                        "diagramOrTableHint" to Schema.string(),
                        "keyTermsToUnderline" to Schema.array(items = Schema.string()),
                        "sourcePageRefs" to Schema.array(items = Schema.integer())
                    ),
                    optionalProperties = listOf(
                        "supplementaryExamPoints",
                        "diagramOrTableHint",
                        "keyTermsToUnderline",
                        "sourcePageRefs"
                    )
                )
            ),
            "importantTables" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "pageNumber" to Schema.integer(),
                        "headers" to Schema.array(items = Schema.string()),
                        "rows" to Schema.array(items = Schema.array(items = Schema.string()))
                    )
                )
            ),
            "importantDiagrams" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "diagramTitle" to Schema.string(),
                        "pageNumber" to Schema.integer(),
                        "labels" to Schema.array(items = Schema.string()),
                        "explanation" to Schema.string(),
                        "needsManualReview" to Schema.boolean()
                    )
                )
            ),
            "activeRecallQuestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "question" to Schema.string(),
                        "expectedKeyPoints" to Schema.array(items = Schema.string()),
                        "sourcePageRef" to Schema.integer()
                    ),
                    optionalProperties = listOf("sourcePageRef")
                )
            ),
            "medicallyQuestionableFlags" to Schema.array(items = Schema.string())
        ),
        optionalProperties = listOf(
            "importantTables",
            "importantDiagrams",
            "activeRecallQuestions",
            "medicallyQuestionableFlags"
        )
    )

    private val flashcardsSchema = Schema.obj(
        properties = mapOf(
            "flashcards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "category" to Schema.enumeration(
                            values = AiFlashcardCategory.entries.map { it.name }
                        ),
                        "frontQuestion" to Schema.string(),
                        "backAnswer" to Schema.string(),
                        "sourcePageRef" to Schema.integer(),
                        "uploadedSourceBasis" to Schema.string(),
                        "isAiSupplementary" to Schema.boolean()
                    ),
                    optionalProperties = listOf("sourcePageRef", "uploadedSourceBasis")
                )
            )
        )
    )

    private fun createModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private suspend fun invokeWithFreeTierFallback(
        schema: Schema,
        multimodalInput: Content? = null,
        promptText: String? = null
    ): Pair<String, String> {
        com.example.data.ai.ensureAppCheckReadyForAi(context, forceRefresh = false)

        suspend fun stream(model: GenerativeModel): String {
            val sb = StringBuilder()
            val flow = if (multimodalInput != null) {
                model.generateContentStream(multimodalInput)
            } else {
                model.generateContentStream(promptText.orEmpty())
            }
            flow.collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            return sb.toString().trim()
        }

        val primary = createModel(PRIMARY_FREE_MODEL, ThinkingLevel.LOW, schema)
        return try {
            val out = withTimeout(PRIMARY_TIMEOUT_MS) { stream(primary) }
            out to PRIMARY_FREE_MODEL
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$PRIMARY_FREE_MODEL timed out; falling back to $FALLBACK_FREE_MODEL", e)
            val fallback = createModel(FALLBACK_FREE_MODEL, ThinkingLevel.MINIMAL, schema)
            val out = withTimeout(FALLBACK_TIMEOUT_MS) { stream(fallback) }
            out to FALLBACK_FREE_MODEL
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.message.orEmpty().contains("app check", ignoreCase = true)) {
                com.example.data.ai.ensureAppCheckReadyForAi(context, forceRefresh = true)
                return try {
                    val retryOut = withTimeout(PRIMARY_TIMEOUT_MS) { stream(primary) }
                    retryOut to PRIMARY_FREE_MODEL
                } catch (retryErr: CancellationException) {
                    throw retryErr
                } catch (retryErr: Exception) {
                    throw IllegalStateException(
                        com.example.data.ai.enrichAppCheckErrorMessage(retryErr.localizedMessage ?: e.localizedMessage),
                        retryErr
                    )
                }
            }
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "$PRIMARY_FREE_MODEL hit transient error; falling back to $FALLBACK_FREE_MODEL", e)
            val fallback = createModel(FALLBACK_FREE_MODEL, ThinkingLevel.MINIMAL, schema)
            val out = withTimeout(FALLBACK_TIMEOUT_MS) { stream(fallback) }
            out to FALLBACK_FREE_MODEL
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || "403" in msg || "401" in msg) return false
            return "429" in msg || "503" in msg || "500" in msg || "timeout" in msg || "unavailable" in msg
        }
        return false
    }

    override suspend fun extractOcr(
        pages: List<NotePageAsset>,
        mbbsYearLabel: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String
    ): Result<OcrExtractionPayload> = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Upload at least one image, PDF, or text note before running OCR."))
        }
        runCatching {
            val orderedPages = pages.sortedBy { it.pageOrder }
            val renderedBitmaps = mutableListOf<Pair<Int, Bitmap>>()
            val plainTextSections = mutableListOf<Pair<Int, String>>()
            var virtualPageNum = 0

            for (asset in orderedPages) {
                val file = File(asset.localFilePath)
                if (!file.exists()) {
                    throw IllegalStateException("Uploaded file missing on device: ${asset.fileName}")
                }
                val lowerName = asset.fileName.lowercase()
                val mime = asset.mimeType.lowercase()

                when {
                    mime.startsWith("text/") || lowerName.endsWith(".txt") || lowerName.endsWith(".md") -> {
                        virtualPageNum += 1
                        val text = file.readText(Charsets.UTF_8).take(20_000)
                        plainTextSections += virtualPageNum to text
                    }
                    mime == "application/pdf" || lowerName.endsWith(".pdf") -> {
                        val bitmaps = renderPdfPages(file, MAX_PAGES_PER_BATCH - renderedBitmaps.size)
                        bitmaps.forEach { bmp ->
                            virtualPageNum += 1
                            renderedBitmaps += virtualPageNum to bmp
                        }
                    }
                    else -> {
                        if (renderedBitmaps.size < MAX_PAGES_PER_BATCH) {
                            val bmp = decodeScaledBitmap(file, MAX_IMAGE_EDGE_PX)
                                ?: throw IllegalStateException("Could not decode image file: ${asset.fileName}")
                            virtualPageNum += 1
                            renderedBitmaps += virtualPageNum to bmp
                        }
                    }
                }
            }

            if (renderedBitmaps.isEmpty() && plainTextSections.isEmpty()) {
                throw IllegalStateException("No readable pages or text found in the uploaded files.")
            }

            // If all uploaded pages are pure plain text (e.g., typed notes), extract deterministically or enrich via AI if available
            if (renderedBitmaps.isEmpty() && plainTextSections.isNotEmpty()) {
                val combined = plainTextSections.joinToString("\n\n") { (p, txt) -> "[Page $p]\n$txt" }
                return@runCatching try {
                    val prompt = buildOcrPrompt(
                        mbbsYearLabel = mbbsYearLabel,
                        subjectName = subjectName,
                        unitTitle = unitTitle,
                        chapterTitle = chapterTitle,
                        topicTitle = topicTitle,
                        subtopicTitle = subtopicTitle,
                        pageCount = plainTextSections.size,
                        inlineText = combined
                    )
                    val (rawJson, _) = invokeWithFreeTierFallback(ocrSchema, promptText = prompt)
                    json.decodeFromString<OcrExtractionPayload>(rawJson)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    parseStructuredPlainTextOcr(plainTextSections)
                }
            }

            try {
                val prompt = buildOcrPrompt(
                    mbbsYearLabel = mbbsYearLabel,
                    subjectName = subjectName,
                    unitTitle = unitTitle,
                    chapterTitle = chapterTitle,
                    topicTitle = topicTitle,
                    subtopicTitle = subtopicTitle,
                    pageCount = renderedBitmaps.size + plainTextSections.size,
                    inlineText = plainTextSections.joinToString("\n\n") { (p, t) -> "[Page $p]\n$t" }
                )
                val inputContent = content {
                    text(prompt)
                    renderedBitmaps.forEach { (pageNo, bmp) ->
                        text("--- Page $pageNo ---")
                        image(bmp)
                    }
                }
                val (rawJson, _) = invokeWithFreeTierFallback(ocrSchema, multimodalInput = inputContent)
                json.decodeFromString<OcrExtractionPayload>(rawJson)
            } finally {
                renderedBitmaps.forEach { (_, bmp) ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
    }

    override suspend fun generateExamNotes(
        verifiedOcr: OcrExtractionPayload,
        mbbsYearLabel: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        markPatterns: List<Int>,
        totalPages: Int
    ): Result<ExamOrientedNotesBundle> = withContext(Dispatchers.IO) {
        if (verifiedOcr.extractedFullText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Verified OCR content is empty. Extract and verify notes first."))
        }
        val activeMarks = markPatterns.filter { it in listOf(2, 5, 10, 15) }.distinct().sorted()
            .ifEmpty { listOf(2, 5, 10, 15) }

        runCatching {
            val prompt = buildExamNotesPrompt(
                verifiedOcr = verifiedOcr,
                mbbsYearLabel = mbbsYearLabel,
                subjectName = subjectName,
                unitTitle = unitTitle,
                chapterTitle = chapterTitle,
                topicTitle = topicTitle,
                subtopicTitle = subtopicTitle,
                markPatterns = activeMarks,
                totalPages = totalPages
            )
            val (rawJson, modelUsed) = invokeWithFreeTierFallback(examNotesSchema, promptText = prompt)
            val parsed = json.decodeFromString<ExamOrientedNotesBundle>(rawJson)
            parsed.copy(
                generatedAtEpochMs = System.currentTimeMillis(),
                modelUsed = modelUsed,
                importantTables = parsed.importantTables.ifEmpty { verifiedOcr.extractedTables },
                importantDiagrams = parsed.importantDiagrams.ifEmpty { verifiedOcr.extractedDiagrams }
            )
        }
    }

    override suspend fun generateFlashcards(
        verifiedOcr: OcrExtractionPayload,
        examNotes: ExamOrientedNotesBundle,
        subjectName: String,
        chapterTitle: String,
        topicTitle: String
    ): Result<List<GeneratedFlashcardDraft>> = withContext(Dispatchers.IO) {
        if (verifiedOcr.extractedFullText.isBlank() && examNotes.sections.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Extract notes or generate exam notes before creating flashcards."))
        }
        runCatching {
            val prompt = buildFlashcardsPrompt(
                verifiedOcr = verifiedOcr,
                examNotes = examNotes,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                topicTitle = topicTitle
            )
            val (rawJson, _) = invokeWithFreeTierFallback(flashcardsSchema, promptText = prompt)
            val envelope = json.decodeFromString<GeneratedFlashcardsEnvelope>(rawJson)
            if (envelope.flashcards.isEmpty()) {
                throw IllegalStateException("AI returned 0 flashcards. Please verify OCR text and retry.")
            }
            envelope.flashcards
        }
    }

    private fun buildOcrPrompt(
        mbbsYearLabel: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        pageCount: Int,
        inlineText: String
    ): String = buildString {
        appendLine("You are a strict MBBS medical OCR and vision transcription engine for MED SIGN.")
        appendLine("Context: $mbbsYearLabel | Subject: $subjectName | Unit: ${unitTitle.ifBlank { "General" }} | Chapter: $chapterTitle | Topic: $topicTitle | Subtopic: ${subtopicTitle.ifBlank { "Core" }}")
        appendLine("Total pages provided: $pageCount (in exact original order).")
        appendLine()
        appendLine("NON-NEGOTIABLE INTEGRITY RULES:")
        appendLine("1. Transcribe handwritten and printed text accurately in page order, prefixing each page with [Page N].")
        appendLine("2. Recognize headings, paragraphs, tables (headers + rows), biochemical/physiological formulas, exact medical terminology, and diagram labels with explanations.")
        appendLine("3. NEVER guess missing words, NEVER hallucinate illegible drug doses/numbers, and NEVER invent content not visible in the uploaded pages.")
        appendLine("4. Whenever handwriting, smudge, glare, or cropped text is unclear, write [UNREADABLE] in extractedFullText AND record an entry in unclearSections with pageNumber, locationHint, rawSnippet, and reason.")
        appendLine("5. Preserve diagrams faithfully in extractedDiagrams and set needsManualReview=true if any label is faint or ambiguous.")
        appendLine("6. Add qualityWarnings if pages appear upside down, low-resolution, or incomplete.")
        if (inlineText.isNotBlank()) {
            appendLine()
            appendLine("Text pages already read from uploaded text files:")
            appendLine(inlineText)
        }
    }

    private fun buildExamNotesPrompt(
        verifiedOcr: OcrExtractionPayload,
        mbbsYearLabel: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        markPatterns: List<Int>,
        totalPages: Int
    ): String = buildString {
        appendLine("You are an MBBS University Examination Academic Notes Architect for MED SIGN.")
        appendLine("Hierarchy: $mbbsYearLabel > $subjectName > ${unitTitle.ifBlank { "Unit" }} > $chapterTitle > $topicTitle ${if (subtopicTitle.isNotBlank()) "> $subtopicTitle" else ""}")
        appendLine("Source page count: $totalPages")
        appendLine("Configured University Mark Patterns to generate: ${markPatterns.joinToString(", ") { "$it-mark" }}")
        appendLine()
        appendLine("STRICT ACADEMIC QUALITY & ANTI-FABRICATION RULES:")
        appendLine("1. Preserve ALL accurate medical information from the ADMIN-VERIFIED UPLOADED NOTES below.")
        appendLine("2. In every structured section, STRICTLY SEPARATE:")
        appendLine("   - uploadedSourcePoints: facts directly supported by the uploaded notes (cite exact page numbers in sourcePageRefs).")
        appendLine("   - supplementaryAiExplanations: standard textbook clarifications added by AI for conceptual completeness.")
        appendLine("3. Include relevant MBBS sections: DEFINITION, CLASSIFICATION, ETIOLOGY, PATHOGENESIS, CLINICAL_FEATURES, INVESTIGATIONS_LAB, TREATMENT_MANAGEMENT, COMPLICATIONS, DIAGRAMS_TABLES, CLINICAL_CORRELATIONS.")
        appendLine("4. Generate one markWiseAnswer for EACH requested mark pattern (${markPatterns.joinToString(", ")}):")
        markPatterns.forEach { m ->
            val p = ExamMarkPattern.fromMarks(m)
            appendLine("   - ${p.label}: ${p.guidance}")
        }
        appendLine("5. NEVER fabricate medical facts, drug dosages not verified, textbook citations, or fake previous-year exam frequency/trends.")
        appendLine("6. If the uploaded notes contain [UNREADABLE] markers, contradictory medical statements, or potentially outdated/questionable facts, DO NOT silently alter them — list them explicitly in medicallyQuestionableFlags and set flaggedForManualReview=true on that section.")
        appendLine("7. Include 4 to 6 activeRecallQuestions anchored to the topic with expectedKeyPoints and sourcePageRef.")
        appendLine("8. Use clear, simple, exam-ready academic English appropriate for $subjectName.")
        appendLine()
        appendLine("--- ADMIN-VERIFIED UPLOADED NOTES OCR ---")
        appendLine(verifiedOcr.extractedFullText.take(24_000))
        if (verifiedOcr.recognizedFormulas.isNotEmpty()) {
            appendLine("Formulas: ${verifiedOcr.recognizedFormulas.joinToString(" | ")}")
        }
        if (verifiedOcr.extractedDiagrams.isNotEmpty()) {
            appendLine("Diagrams from notes: ${verifiedOcr.extractedDiagrams.joinToString(" ; ") { "${it.diagramTitle} (p.${it.pageNumber}): ${it.labels.joinToString()}" }}")
        }
        if (verifiedOcr.unclearSections.isNotEmpty()) {
            appendLine("Unclear OCR regions flagged: ${verifiedOcr.unclearSections.joinToString(" ; ") { "p.${it.pageNumber} ${it.locationHint}: ${it.reason}" }}")
        }
    }

    private fun buildFlashcardsPrompt(
        verifiedOcr: OcrExtractionPayload,
        examNotes: ExamOrientedNotesBundle,
        subjectName: String,
        chapterTitle: String,
        topicTitle: String
    ): String = buildString {
        appendLine("Generate high-yield MBBS spaced-repetition flashcards for MED SIGN.")
        appendLine("Subject: $subjectName | Chapter: $chapterTitle | Topic: $topicTitle")
        appendLine()
        appendLine("RULES:")
        appendLine("1. Generate 10 to 14 crisp, active-recall flashcards covering ALL 6 categories:")
        appendLine("   - QA_CARD (Question & Answer)")
        appendLine("   - DEFINITION_CLASSIFICATION (Definitions & Classifications)")
        appendLine("   - FACTS_DIFFERENCES (Important Facts & Key Differences)")
        appendLine("   - CLINICAL_CASE (Clinical Vignette / Case-based)")
        appendLine("   - INVESTIGATION_DIAGNOSIS (Investigations & Lab Diagnosis)")
        appendLine("   - HIGH_YIELD_EXAM (High-Yield University Exam Concepts)")
        appendLine("2. Anchor cards directly to the uploaded notes whenever possible: include sourcePageRef (1-based page number) and short uploadedSourceBasis quote.")
        appendLine("3. Mark isAiSupplementary=true ONLY when the card uses supplementary explanation rather than direct uploaded notes.")
        appendLine("4. NEVER fabricate medical facts, references, or fake PYQ statistics.")
        appendLine()
        appendLine("--- VERIFIED UPLOADED NOTES ---")
        appendLine(verifiedOcr.extractedFullText.take(12_000))
        appendLine("--- STRUCTURED EXAM NOTES SUMMARY ---")
        appendLine(examNotes.topicSummary)
        examNotes.sections.forEach { sec ->
            appendLine("${sec.title}: ${sec.uploadedSourcePoints.joinToString("; ")}")
        }
    }

    private fun renderPdfPages(pdfFile: File, maxPages: Int): List<Bitmap> {
        if (maxPages <= 0) return emptyList()
        val result = mutableListOf<Bitmap>()
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = minOf(renderer.pageCount, maxPages)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val scale = MAX_IMAGE_EDGE_PX.toFloat() / max(page.width, page.height).coerceAtLeast(1)
                        val targetW = (page.width * scale.coerceAtMost(2.0f)).roundToInt().coerceAtLeast(480)
                        val targetH = (page.height * scale.coerceAtMost(2.0f)).roundToInt().coerceAtLeast(480)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        result += bmp
                    }
                }
            }
        }
        return result
    }

    private fun decodeScaledBitmap(file: File, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while (max(rawW / sample, rawH / sample) > maxEdge * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val largest = max(decoded.width, decoded.height)
        if (largest <= maxEdge) return decoded
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * ratio).roundToInt().coerceAtLeast(1),
            (decoded.height * ratio).roundToInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun parseStructuredPlainTextOcr(pages: List<Pair<Int, String>>): OcrExtractionPayload {
        val fullText = pages.joinToString("\n\n") { (p, txt) -> "[Page $p]\n${txt.trim()}" }
        val headings = mutableListOf<String>()
        val formulas = mutableListOf<String>()
        val unclear = mutableListOf<OcrUnclearSection>()
        pages.forEach { (pageNo, text) ->
            text.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
                if (line.endsWith(":") || line.startsWith("#") || (line.length in 4..60 && line == line.uppercase())) {
                    headings += line.trimStart('#', ' ').trimEnd(':')
                }
                if ("=" in line && line.length <= 120) {
                    formulas += line
                }
                if ("[unreadable]" in line.lowercase() || "???" in line) {
                    unclear += OcrUnclearSection(
                        pageNumber = pageNo,
                        locationHint = "Inline marker",
                        rawSnippet = line.take(120),
                        reason = "Marked unreadable in source text; requires manual verification"
                    )
                }
            }
        }
        return OcrExtractionPayload(
            extractedFullText = fullText,
            recognizedHeadings = headings.distinct().take(20),
            recognizedFormulas = formulas.distinct().take(12),
            medicalTerminology = emptyList(),
            extractedTables = emptyList(),
            extractedDiagrams = emptyList(),
            unclearSections = unclear,
            qualityWarnings = listOf("Extracted directly from uploaded plain-text note; verify medical terminology before generating exam notes.")
        )
    }

    companion object {
        private const val PRIMARY_FREE_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_FREE_MODEL = "gemini-3.1-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 45_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_PAGES_PER_BATCH = 12
        private const val MAX_IMAGE_EDGE_PX = 1600
    }
}
