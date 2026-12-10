package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.ComparisonTable
import com.example.domain.model.DiagramEdgeSpec
import com.example.domain.model.DiagramNodeSpec
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.FlowchartStep
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.QuestionItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

private const val TAG = "SmartExamNoteGen"

@Serializable
data class GeneratedSmartNotePayload(
    val level1Understand: String,
    val level2Learn: String,
    val examSections: List<ExamNoteSection> = emptyList(),
    val comparisonTables: List<ComparisonTable> = emptyList(),
    val flowchart: FlowchartBlock? = null,
    val diagrams: List<GeneratedDiagramDto> = emptyList(),
    val vivaPearls: List<String> = emptyList(),
    val questionIdentifiedConfidently: Boolean = true,
    val identificationIssue: String = ""
)

@Serializable
data class GeneratedDiagramDto(
    val title: String,
    val category: String,
    val caption: String,
    val diagramType: String,
    val nodes: List<DiagramNodeSpec> = emptyList(),
    val edges: List<DiagramEdgeSpec> = emptyList(),
    val legendItems: List<String> = emptyList()
)

class SmartExamNoteGenerator(
    private val context: Context?
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val noteSchema = Schema.obj(
        properties = mapOf(
            "level1Understand" to Schema.string(
                description = "Simple English intuition explaining difficult medical terms without losing scientific accuracy."
            ),
            "level2Learn" to Schema.string(
                description = "Complete medical explanation covering mechanisms, classifications, and clinical correlations."
            ),
            "examSections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "heading" to Schema.string(description = "Numbered MBBS University Exam heading aligned strictly to the exact question/subparts, including estimated mark weight for multi-part LAQs (e.g., '1. Part A — Define Health (2 Marks)', '2. Part B — Changing Concepts of Health (4 Marks)'). Split heavy 10M/15M subparts across consecutive headings when needed for clarity."),
                        "summary" to Schema.string(description = "Authoritative textbook opening paragraph or exact verbatim WHO/standard definition plus landmark updates (e.g., 1986 Ottawa Charter where applicable) ready to write directly in a university answer booklet."),
                        "bulletPoints" to Schema.array(
                            items = Schema.string(),
                            description = "Thorough examiner-scoring university exam points. For 10-mark and 15-mark LAQs, DO NOT give 1-line summaries: write rich 2–4 sentence points formatted as 'Concept / Subheading: Detailed textbook explanation with named theories/authors, mechanisms, clinical signs or objective assessment criteria, limitations/significance, concrete examples, and standard regimens/values.'"
                        ),
                        "keyTerms" to Schema.array(
                            items = Schema.string(),
                            description = "3–6 high-yield examiner buzzwords, eponyms, named authors/theories, or diagnostic criteria the student should underline in the exam script."
                        )
                    ),
                    optionalProperties = listOf("summary", "keyTerms")
                ),
                description = "MBBS University Theory Paper answer sections calibrated to achieve full marks for the exact question and target marks."
            ),
            "comparisonTables" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "columns" to Schema.array(items = Schema.string()),
                        "rows" to Schema.array(items = Schema.array(items = Schema.string()))
                    )
                ),
                description = "Comparison or classification tables when helpful (empty if not applicable)."
            ),
            "flowchart" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string(),
                    "steps" to Schema.array(
                        items = Schema.obj(
                            properties = mapOf(
                                "label" to Schema.string(),
                                "detail" to Schema.string(),
                                "role" to Schema.enumeration(
                                    values = listOf("ANATOMY", "PATHOLOGY", "CLINICAL", "INVESTIGATION", "TREATMENT"),
                                    description = "Colour role for this step."
                                )
                            ),
                            optionalProperties = listOf("detail")
                        )
                    )
                ),
                nullable = true
            ),
            "diagrams" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "category" to Schema.enumeration(
                            values = listOf(
                                "Anatomy",
                                "Pathology",
                                "Pathophysiology",
                                "Classification",
                                "Clinical Process",
                                "Investigation",
                                "Surgical Procedure",
                                "Comparison Chart"
                            )
                        ),
                        "caption" to Schema.string(description = "Include 'Draw in Exam:' tip describing what neat labelled sketch to draw in the university booklet plus key landmarks."),
                        "diagramType" to Schema.enumeration(
                            values = listOf(
                                "ANATOMY_LAYERS",
                                "PATHOPHYSIOLOGY_CYCLE",
                                "CLASSIFICATION_TREE",
                                "CLINICAL_ALGORITHM",
                                "SURGICAL_STEPS"
                            )
                        ),
                        "nodes" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "id" to Schema.string(),
                                    "label" to Schema.string(description = "Short readable anatomical/clinical label (<= 5 words)."),
                                    "sublabel" to Schema.string(description = "Brief clarifying structure or mechanism."),
                                    "groupOrLayer" to Schema.string(description = "Anatomical layer, branch, or stage."),
                                    "role" to Schema.enumeration(
                                        values = listOf("ANATOMY", "PATHOLOGY", "VASCULAR", "NEURAL", "CLINICAL", "TREATMENT")
                                    )
                                ),
                                optionalProperties = listOf("sublabel", "groupOrLayer")
                            )
                        ),
                        "edges" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "fromId" to Schema.string(),
                                    "toId" to Schema.string(),
                                    "arrowLabel" to Schema.string()
                                ),
                                optionalProperties = listOf("arrowLabel")
                            )
                        ),
                        "legendItems" to Schema.array(items = Schema.string())
                    ),
                    optionalProperties = listOf("edges", "legendItems")
                ),
                description = "1 to 2 compulsory medically accurate labelled diagram blueprints (ALWAYS non-empty)."
            ),
            "vivaPearls" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 high-yield practical, viva, and examiner-trap points strictly about this exact question."
            ),
            "questionIdentifiedConfidently" to Schema.boolean(
                description = "Set to true ONLY if the exact medical question and all its subparts are clear and identifiable. Set to false if the prompt is corrupted, truncated, or unidentifiable."
            ),
            "identificationIssue" to Schema.string(
                description = "Empty string when questionIdentifiedConfidently is true; otherwise explain clearly why the question could not be confidently identified."
            )
        ),
        optionalProperties = listOf(
            "comparisonTables",
            "flowchart",
            "vivaPearls",
            "questionIdentifiedConfidently",
            "identificationIssue"
        )
    )

    private fun createStructuredNoteModel(
        modelName: String,
        level: ThinkingLevel?,
        maxTokens: Int = 16384
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = noteSchema
                maxOutputTokens = maxTokens
                if (level != null) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                }
            }
        )

    private val primaryNoteModel by lazy {
        createStructuredNoteModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW, maxTokens = 16384)
    }

    private val primaryLaqNoteModel by lazy {
        createStructuredNoteModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.MEDIUM, maxTokens = 16384)
    }

    private val fallbackNoteModel by lazy {
        createStructuredNoteModel(modelName = "gemini-3.1-flash-lite", level = ThinkingLevel.LOW, maxTokens = 16384)
    }

    private val tertiaryNoteModel by lazy {
        createStructuredNoteModel(modelName = "gemini-2.5-flash", level = null, maxTokens = 8192)
    }

    private val diagramImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun isValidCompleteNoteJson(raw: String): Boolean {
        if (raw.isBlank()) return false
        return runCatching {
            val parsed = parseSmartNotePayload(raw)
            !parsed.questionIdentifiedConfidently || parsed.examSections.isNotEmpty()
        }.getOrDefault(false)
    }

    private fun isTruncatedOrParseFailure(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return e is kotlinx.serialization.SerializationException ||
            "unexpected eof" in msg ||
            "had 'eof'" in msg ||
            "expected end of" in msg ||
            "json input" in msg ||
            "truncated" in msg
    }

    private fun formatUserFacingNoteError(e: Exception): String {
        if (isTruncatedOrParseFailure(e)) {
            return "The AI answer stream was interrupted before finishing. Please tap Retry to generate the complete note."
        }
        val raw = e.localizedMessage.orEmpty()
        if (raw.contains("JSON input:", ignoreCase = true) || raw.contains("at path: $.", ignoreCase = true)) {
            return "The AI answer stream was interrupted before finishing. Please tap Retry to generate the complete note."
        }
        return enrichAppCheckErrorMessage(
            raw.ifBlank { "Failed to generate Smart Exam Note via Firebase AI Logic." }
        )
    }

    private suspend fun generateStructuredNoteJson(
        promptText: String? = null,
        multimodalInput: com.google.firebase.ai.type.Content? = null,
        isLongEssay: Boolean = false
    ): String {
        ensureAppCheckReadyForAi(context, forceRefresh = false)

        suspend fun fetchUnary(model: GenerativeModel): String {
            val unary = if (multimodalInput != null) {
                model.generateContent(multimodalInput)
            } else {
                model.generateContent(promptText.orEmpty())
            }
            return unary.text.orEmpty()
        }

        suspend fun streamFrom(model: GenerativeModel): String {
            val buffer = StringBuilder()
            try {
                val flow = if (multimodalInput != null) {
                    model.generateContentStream(multimodalInput)
                } else {
                    model.generateContentStream(promptText.orEmpty())
                }
                flow.collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (streamErr: Exception) {
                val partial = buffer.toString()
                if (isValidCompleteNoteJson(partial)) return partial
                val msg = streamErr.message.orEmpty().lowercase()
                if ("app check" in msg || "403" in msg || "404" in msg || "400" in msg) {
                    throw streamErr
                }
                Log.w(TAG, "Stream interrupted with incomplete JSON (${partial.length} chars); retrying unary request.", streamErr)
                return fetchUnary(model)
            }
            val collected = buffer.toString()
            if (isValidCompleteNoteJson(collected)) return collected
            Log.w(TAG, "Stream completed with incomplete/empty JSON (${collected.length} chars); retrying unary request.")
            return fetchUnary(model)
        }

        val primary = if (isLongEssay) primaryLaqNoteModel else primaryNoteModel
        val primaryTimeout = if (isLongEssay) PRIMARY_LAQ_TIMEOUT_MS else PRIMARY_TIMEOUT_MS
        val models = listOf(
            "gemini-4-hydrogen" to Pair(primary, primaryTimeout),
            "gemini-3.1-flash-lite" to Pair(fallbackNoteModel, FALLBACK_TIMEOUT_MS),
            "gemini-2.5-flash" to Pair(tertiaryNoteModel, FALLBACK_TIMEOUT_MS)
        )
        var lastError: Exception? = null
        var appCheckRetried = false
        for ((index, entry) in models.withIndex()) {
            val (modelLabel, modelAndTimeout) = entry
            val (model, timeoutMs) = modelAndTimeout
            try {
                val out = withTimeout(timeoutMs) { streamFrom(model) }
                if (isValidCompleteNoteJson(out)) return out
                val truncatedErr = IllegalStateException(
                    "$modelLabel returned truncated or incomplete JSON (${out.length} chars)."
                )
                lastError = truncatedErr
                Log.w(TAG, "Note model $modelLabel returned incomplete JSON; failing over to next model.")
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Note model $modelLabel timed out after ${timeoutMs}ms; trying next model", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message.orEmpty().lowercase()
                if ("app check" in msg && !appCheckRetried) {
                    appCheckRetried = true
                    Log.w(TAG, "App Check rejected $modelLabel; forcing fresh App Check token refresh and retrying once.")
                    ensureAppCheckReadyForAi(context, forceRefresh = true)
                    try {
                        val retryOut = withTimeout(timeoutMs) { streamFrom(model) }
                        if (isValidCompleteNoteJson(retryOut)) return retryOut
                    } catch (retryErr: CancellationException) {
                        throw retryErr
                    } catch (retryErr: Exception) {
                        throw IllegalStateException(
                            formatUserFacingNoteError(retryErr),
                            retryErr
                        )
                    }
                }
                lastError = e
                val hasMoreModels = index < models.lastIndex
                if (!hasMoreModels || (!isTransientAiFailure(e) && !isTruncatedOrParseFailure(e))) {
                    if (!hasMoreModels) throw e
                    val isModelNotFound = "not found" in msg || "404" in msg || "unsupported" in msg
                    if (!isModelNotFound) throw e
                }
                Log.w(TAG, "Note model $modelLabel failed; failing over to next model", e)
            }
        }
        throw lastError ?: IllegalStateException("All AI note models failed to respond.")
    }

    suspend fun generateSmartExamNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        correctionFeedback: String? = null
    ): Result<GeneratedSmartNotePayload> {
        return try {
            val prompt = buildSmartNotePrompt(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption,
                correctionFeedback = correctionFeedback
            )
            val isLongEssay = marksOption.marks >= ExamMarksOption.TEN.marks
            val rawJson = generateStructuredNoteJson(promptText = prompt, isLongEssay = isLongEssay)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response."))
            }

            var payload = parseSmartNotePayload(rawJson)
            if (payload.questionIdentifiedConfidently && payload.examSections.isEmpty()) {
                return Result.failure(IllegalStateException("Generated note had no exam sections."))
            }

            // Automatic full-marks depth gate for 10M & 15M university LAQs:
            // If Gemini returned condensed 1-line summaries instead of full textbook explanations,
            // run 1 targeted expansion pass strictly on the exact asked subparts.
            val minWordsForMarks = when (marksOption) {
                ExamMarksOption.TEN -> 550
                ExamMarksOption.FIFTEEN -> 820
                else -> 0
            }
            if (
                minWordsForMarks > 0 &&
                correctionFeedback.isNullOrBlank() &&
                payload.questionIdentifiedConfidently
            ) {
                val initialWords = estimateExamLevelWordCount(payload)
                if (initialWords < minWordsForMarks) {
                    val targetRange = if (marksOption == ExamMarksOption.TEN) "1,000–1,400" else "1,400–1,900"
                    Log.i(
                        TAG,
                        "LAQ note for ${question.id} (${marksOption.marks}M) had only $initialWords words; running full-marks expansion pass."
                    )
                    val expansionInstruction = buildString {
                        append("Your previous answer was too condensed (~$initialWords words in Level 3) to score full ${marksOption.marks}/${marksOption.marks} marks in an Indian MBBS University exam. ")
                        append("Expand EVERY requested subpart into thorough 2–4 sentence textbook explanations to reach $targetRange words in Level 3: ")
                        append("include exact verbatim definitions + landmark modern updates (e.g., 1986 Ottawa Charter where relevant), ")
                        append("named textbook authors/theories, objective clinical signs and assessment criteria for every concept/dimension/type, ")
                        append("limitations or clinical relevance, and additional/minor textbook categories examiners award full marks for. ")
                        append("Do NOT add unrelated syllabus topics — deepen ONLY the exact asked subparts.")
                    }
                    val expandedPrompt = buildSmartNotePrompt(
                        question = question,
                        subjectName = subjectName,
                        chapterTitle = chapterTitle,
                        marksOption = marksOption,
                        correctionFeedback = expansionInstruction
                    )
                    val expandedPayload = runCatching {
                        val expandedJson = generateStructuredNoteJson(
                            promptText = expandedPrompt,
                            isLongEssay = true
                        )
                        if (expandedJson.isNotBlank()) parseSmartNotePayload(expandedJson) else null
                    }.getOrNull()
                    if (
                        expandedPayload != null &&
                        expandedPayload.questionIdentifiedConfidently &&
                        expandedPayload.examSections.isNotEmpty() &&
                        estimateExamLevelWordCount(expandedPayload) > initialWords
                    ) {
                        payload = expandedPayload
                    }
                }
            }

            Result.success(payload)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Smart note generation timed out", e)
            Result.failure(
                IllegalStateException("Generation timed out while writing full-marks detail. Please retry.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Smart note generation failed", e)
            Result.failure(
                IllegalStateException(
                    formatUserFacingNoteError(e)
                )
            )
        }
    }

    suspend fun generateSmartExamNoteFromPdf(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pdfBytes: ByteArray
    ): Result<GeneratedSmartNotePayload> {
        if (pdfBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selected PDF file is empty."))
        }
        if (pdfBytes.size > MAX_PDF_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "PDF exceeds the 15 MB inline upload limit. Please upload the relevant chapter or topic excerpt."
                )
            )
        }

        return try {
            val prompt = buildPdfStudyNotePrompt(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption
            )
            val multimodalInput = content(role = "user") {
                inlineData(pdfBytes, "application/pdf")
                text(prompt)
            }
            val isLongEssay = marksOption.marks >= ExamMarksOption.TEN.marks
            val rawJson = generateStructuredNoteJson(multimodalInput = multimodalInput, isLongEssay = isLongEssay)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response for the uploaded PDF."))
            }

            val payload = parseSmartNotePayload(rawJson)
            if (payload.examSections.isEmpty()) {
                return Result.failure(
                    IllegalStateException("Could not extract relevant exam sections from this PDF for the selected question.")
                )
            }
            Result.success(payload)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "PDF Smart note generation timed out", e)
            Result.failure(
                IllegalStateException("PDF extraction timed out after 60 seconds. Try a smaller chapter PDF.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "PDF Smart note generation failed", e)
            Result.failure(
                IllegalStateException(
                    formatUserFacingNoteError(e)
                )
            )
        }
    }

    suspend fun generateSmartExamNoteFromPdfPages(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pageBitmaps: List<Bitmap>,
        pageRangeLabel: String
    ): Result<GeneratedSmartNotePayload> {
        if (pageBitmaps.isEmpty()) {
            return Result.failure(IllegalArgumentException("No PDF pages were selected for extraction."))
        }
        return try {
            val prompt = buildPdfStudyNotePrompt(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption
            ) + "\nSelected Study PDF Pages: $pageRangeLabel"

            val multimodalInput = content(role = "user") {
                pageBitmaps.forEach { page -> image(page) }
                text(prompt)
            }
            val isLongEssay = marksOption.marks >= ExamMarksOption.TEN.marks
            val rawJson = generateStructuredNoteJson(multimodalInput = multimodalInput, isLongEssay = isLongEssay)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response for the selected PDF pages."))
            }

            val payload = parseSmartNotePayload(rawJson)
            if (payload.examSections.isEmpty()) {
                return Result.failure(
                    IllegalStateException("Could not extract relevant exam sections from pages $pageRangeLabel for this question.")
                )
            }
            Result.success(payload)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Large PDF page synthesis timed out", e)
            Result.failure(
                IllegalStateException("Page synthesis timed out after 60 seconds. Try selecting fewer pages (e.g. 3–6 pages).")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Large PDF page synthesis failed", e)
            Result.failure(
                IllegalStateException(
                    formatUserFacingNoteError(e)
                )
            )
        }
    }

    suspend fun generateDiagramIllustration(
        diagramSpec: MedicalDiagramSpec,
        questionText: String,
        subjectName: String
    ): Result<String> {
        val appContext = context ?: return Result.failure(
            IllegalStateException("Android context unavailable to save diagram illustration.")
        )
        return try {
            ensureAppCheckReadyForAi(appContext, forceRefresh = false)
            val labelsList = diagramSpec.nodes.joinToString(", ") { it.label }
            val prompt = buildString {
                appendLine("Create a clean, textbook-grade, colourful MBBS medical educational illustration for:")
                appendLine("Subject: $subjectName")
                appendLine("Topic: $questionText")
                appendLine("Diagram Title: ${diagramSpec.title} (${diagramSpec.category})")
                appendLine("Required labelled structures: $labelsList")
                appendLine("Style requirements: crisp white medical textbook background, consistent anatomical colour coding (arteries red, veins blue, nerves yellow/amber, normal tissue teal, surgical/pathologic highlights clearly contrasted), clear pointer arrows, legible horizontal labels, zero clutter or decorative fluff.")
            }

            val response = withTimeout(60_000L) {
                diagramImageModel.generateContent(prompt)
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: return Result.failure(
                    IllegalStateException("Model did not return an image for this diagram.")
                )

            val savedPath = saveDiagramBitmap(appContext, diagramSpec.id, bitmap)
            Result.success(savedPath)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Diagram image generation timed out", e)
            Result.failure(IllegalStateException("Diagram illustration timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Diagram image generation failed", e)
            Result.failure(
                IllegalStateException(
                    enrichAppCheckErrorMessage(
                        e.localizedMessage ?: "Failed to generate medical illustration."
                    )
                )
            )
        }
    }

    fun parseSmartNotePayload(rawJson: String): GeneratedSmartNotePayload {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        val jsonSlice = if (firstBrace >= 0 && lastBrace > firstBrace) {
            cleaned.substring(firstBrace, lastBrace + 1)
        } else {
            cleaned
        }
        return json.decodeFromString(GeneratedSmartNotePayload.serializer(), jsonSlice)
    }

    internal fun estimateExamLevelWordCount(payload: GeneratedSmartNotePayload): Int {
        val text = buildString {
            payload.examSections.forEach { section ->
                append(section.heading).append(' ')
                append(section.summary).append(' ')
                section.bulletPoints.forEach { append(it).append(' ') }
            }
            payload.comparisonTables.forEach { table ->
                append(table.title).append(' ')
                table.rows.forEach { row ->
                    row.forEach { append(it).append(' ') }
                }
            }
        }
        return text.trim()
            .split(Regex("""\s+"""))
            .count { it.isNotBlank() }
    }

    private fun saveDiagramBitmap(context: Context, diagramId: String, bitmap: Bitmap): String {
        val dir = File(context.filesDir, "diagrams").apply { mkdirs() }
        val safeName = diagramId.replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
        val file = File(dir, "$safeName.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return file.absolutePath
    }

    companion object {
        const val MAX_PDF_BYTES = 15 * 1024 * 1024
        private const val PRIMARY_TIMEOUT_MS = 40_000L
        private const val PRIMARY_LAQ_TIMEOUT_MS = 65_000L
        private const val FALLBACK_TIMEOUT_MS = 60_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        private fun textbookAnchorFor(subjectName: String): String {
            val s = subjectName.lowercase()
            return when {
                "psm" in s || "spm" in s || "community" in s || "preventive" in s ->
                    "Park's Textbook of Preventive and Social Medicine (28th Edition) & WHO / NMC CBME standards"
                "ent" in s || "oto" in s || "ear" in s ->
                    "P.L. Dhingra & Shruti Dhingra's Diseases of Ear, Nose and Throat & Scott-Brown's"
                "ophth" in s || "eye" in s ->
                    "A.K. Khurana's Comprehensive Ophthalmology & Parsons' Diseases of the Eye"
                "fmt" in s || "forensic" in s || "toxicology" in s ->
                    "K.S. Narayan Reddy's Essentials of Forensic Medicine and Toxicology & Rajesh Bardale"
                else ->
                    "Standard Indian MBBS University Textbooks (Park, Dhingra, Khurana, Reddy, Robbins, Harrison, Bailey & Love) & NMC CBME"
            }
        }

        private fun marksGuidanceFor(marksOption: ExamMarksOption): String = when (marksOption) {
            ExamMarksOption.TWO ->
                "2 Marks VSAQ (~100–150 words in Level 3): Exact verbatim textbook/WHO definition + 4–5 examiner-scoring points with key terms and 1 concrete clinical/textbook example."
            ExamMarksOption.THREE ->
                "3 Marks SAQ (~200–280 words in Level 3): 3–4 tight numbered headings with complete explanations, examiner keywords, and a compact labelled diagram."
            ExamMarksOption.FIVE ->
                "5 Marks SAQ (~450–600 words in Level 3): 4–6 thorough numbered MBBS university headings answering every subpart in full textbook depth (definitions, mechanisms/classifications, clinical signs/criteria, management/significance) + labelled diagram & summary table."
            ExamMarksOption.TEN ->
                "10 Marks Full-Marks Distinction LAQ (TARGET 1,000–1,400 words in Level 3 across 6–10 comprehensive numbered sections): Write a COMPLETE university answer booklet script capable of scoring 9–10/10 — NEVER condensed 1-line bullet summaries! Allocate explicit mark weights across subparts (e.g., 2M + 4M + 4M for a 3-part question). For EVERY definition include the exact verbatim textbook/WHO phrasing PLUS landmark operational updates (e.g., 1986 Ottawa Charter update). For EVERY concept, type, classification item, or dimension requested ('write in detail'), write 2–4 complete textbook sentences covering: (a) core principle & named author/theory (e.g., Germ theory of disease, Dubos' ecological equilibrium, Intersectoral coordination), (b) concrete clinical signs, objective assessment criteria, or diagnostic parameters, (c) limitations/criticism or clinical relevance, and (d) any minor/additional textbook categories examiners check for full marks. Include a high-yield comparison/summary table, a stepwise flowchart, and 1–2 neat labelled exam diagrams."
            ExamMarksOption.FIFTEEN ->
                "15 Marks Honours Essay LAQ (TARGET 1,400–1,900 words in Level 3 across 8–12 comprehensive numbered sections): Exhaustive Indian MBBS university essay answer covering every requested subpart in complete textbook depth with verbatim definitions & updates, named authors/theories, full classifications, pathophysiologic cascades, diagnostic/assessment criteria, clinical signs, stepwise medical/surgical management with doses where relevant, limitations/complications, and additional textbook categories + 2 labelled diagrams, comparison table, and flowchart."
        }

        fun buildSmartNotePrompt(
            question: QuestionItem,
            subjectName: String,
            chapterTitle: String,
            marksOption: ExamMarksOption,
            correctionFeedback: String? = null
        ): String {
            val lengthGuidance = marksGuidanceFor(marksOption)
            val textbookAnchor = textbookAnchorFor(subjectName)
            val spec = com.example.data.notes.QuestionContentValidator.parseQuestion(question)

            return buildString {
                appendLine("You are a senior Indian MBBS university examiner & gold-medalist educator writing a distinction-grade model theory answer script aligned with $textbookAnchor (NMC CBME, MUHS, RGUHS, NTRUHS, Dr. YSRUHS).")
                appendLine("Persistent Question ID: ${spec.questionId}")
                appendLine("Subject: $subjectName (subjectId=${spec.subjectId})")
                appendLine("Chapter: $chapterTitle (chapterId=${spec.chapterId})")
                if (!spec.topicId.isNullOrBlank()) {
                    appendLine("Topic ID: ${spec.topicId}")
                }
                appendLine("Syllabus Version: ${spec.syllabusVersion}")
                appendLine("Question Format: ${question.questionType.label}")
                if (question.originalStarMark.isNotEmpty()) {
                    appendLine("Times Medico Importance: ${question.originalStarMark}")
                }
                appendLine("Exact Question: ${spec.exactQuestionText}")
                if (spec.subparts.size >= 2) {
                    appendLine("REQUIRED ORDERED SUBPARTS (answer EVERY part below in this EXACT sequence with proportional mark-weight depth):")
                    spec.subparts.forEachIndexed { idx, part ->
                        appendLine("  ${idx + 1}. Part ${part.label}: ${part.text}")
                    }
                }
                if (!question.remarks.isNullOrBlank()) {
                    appendLine("Additional Exam Focus Remark: ${question.remarks}")
                }
                appendLine("Target Marks & Mandatory Depth: $lengthGuidance")
                if (!correctionFeedback.isNullOrBlank()) {
                    appendLine()
                    appendLine("PREVIOUS OUTPUT FLAGGED — STRICT CORRECTION REQUIRED:")
                    appendLine(correctionFeedback)
                    appendLine("Regenerate strictly for the Exact Question and every Required Ordered Subpart above, fixing all listed gaps without adding unrelated chapter topics.")
                }
                appendLine()
                appendLine("Mandatory MBBS University Full-Marks Model & Strict Relevance Rules:")
                appendLine("1. Do NOT promise guaranteed full marks; instead deliver the actual exhaustive textbook content examiners expect for top-band scoring.")
                appendLine("2. STRICT QUESTION SCOPING (CRITICAL): Answer ONLY the exact question and subparts given above. NEVER substitute a neighbouring topic, previous question, or generic multi-topic chapter summary.")
                appendLine("3. NO UNRELATED CHAPTER TOPIC MIXING: Do NOT insert separate syllabus topics merely because they belong to the same chapter (e.g., do NOT insert Natural History of Disease, Levels of Prevention, Iceberg Phenomenon, Cold Chain, Triage, Case-Control/Cohort, or Biostatistics unless explicitly asked in the Exact Question above). Deepen the exact asked subparts instead of padding with unrelated topics.")
                appendLine("4. QUESTION CONFIDENCE CHECK: If the question text is ambiguous, incomplete, or cannot be confidently identified as a valid medical question, set questionIdentifiedConfidently=false and explain in identificationIssue instead of guessing.")
                appendLine("5. LEVEL 1 (level1Understand): Explain THIS exact question and every subpart in clear, intuitive English with relatable medical analogies without losing scientific accuracy.")
                appendLine("6. LEVEL 2 (level2Learn): Complete conceptual, textbook, and clinical correlation covering underlying theories, classifications, assessment criteria, mnemonics, and reasoning specifically for THIS question.")
                appendLine("7. LEVEL 3 (examSections — Indian MBBS University Distinction Answer Script):")
                appendLine("   - Answer EVERY subpart (e.g., Part A, Part B, Part C) in the EXACT order asked using clear numbered headings matching each subpart (and split heavy 'write in detail' subparts across 2–3 consecutive numbered sections when covering 4+ concepts or 6+ dimensions so nothing is crammed into 1-line bullets).")
                appendLine("   - DEFINITIONS: Always quote the exact verbatim latest-edition Indian textbook/WHO definition without paraphrasing or using outdated editions — e.g., for PSM Epidemiology use Park's PSM (28th Ed.): \"The study of the occurrence and distribution of health-related events, states, and processes in specified populations, including the study of the determinants influencing such processes, and the application of this knowledge to control relevant health problems.\"; for Health use WHO 1948 verbatim + 1986 Ottawa Charter operational update.")
                appendLine("   - FULL-MARKS EXPANSION FOR 'WRITE IN DETAIL' / 10M / 15M QUESTIONS: NEVER give 1-line condensed definitions. Format each point as 'Concept / Sub-item: Full 2–4 sentence textbook explanation' that explicitly names textbook theories/authors (e.g., Germ theory of disease, Dubos' ecological equilibrium, Intersectoral coordination), objective signs/assessment criteria (e.g., normal vitals/anthropometry/skin/sleep for Physical health; absence of internal conflict & reality testing for Mental health), limitations/criticism, clinical examples, and standard additional/non-medical sub-categories examiners look for.")
                appendLine("   - CLINICAL / SURGICAL / PHARMACOLOGICAL QUESTIONS: Include exact anatomical boundaries, etiologic agents, pathogenesis cascade, cardinal signs/eponyms, gold-standard investigations with findings, stepwise medical/surgical management with first-line drug regimens & doses, and key complications.")
                appendLine("   - Populate 'keyTerms' with 3–6 high-yield examiner buzzwords, named authors, criteria, or eponyms per section that students must underline in the answer booklet.")
                appendLine("8. COMPULSORY Labelled Diagrams (diagrams): NEVER return an empty diagrams list. Provide 1–2 medically accurate labelled diagram blueprints directly depicting THIS question (4–7 concise node labels <= 5 words each, directional edges, and anatomical/pathological role colors). Begin each diagram caption with 'Draw in Exam:' explaining exactly what neat labelled sketch to draw in the university paper.")
                appendLine("9. Flowcharts & Comparison Tables: Include a stepwise flowchart AND at least 1 structured comparison/summary table strictly relevant to THIS question (for 5M/10M/15M answers) to maximize visual presentation and examiner readability.")
            }
        }

        fun buildPdfStudyNotePrompt(
            question: QuestionItem,
            subjectName: String,
            chapterTitle: String,
            marksOption: ExamMarksOption,
            correctionFeedback: String? = null
        ): String {
            val basePrompt = buildSmartNotePrompt(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption,
                correctionFeedback = correctionFeedback
            )
            return buildString {
                appendLine(basePrompt)
                appendLine()
                appendLine("USER-UPLOADED STUDY PDF INSTRUCTIONS (CRITICAL):")
                appendLine("- Use the attached study notes PDF (such as coaching/Marrow notes, class handouts, or textbook pages) as your primary reference for facts, classifications, clinical pearls, drug regimens, and diagram labels relevant to this exact question.")
                appendLine("- Synthesize ORIGINAL Indian MBBS University Theory Exam Model answers in clean structured prose and thorough multi-sentence points — NEVER copy copyrighted sentences or proprietary branding verbatim from the PDF.")
                appendLine("- Convert any relevant diagrams, schematics, or algorithms visible in the PDF into clean labelled diagram blueprints ('diagrams') with 'Draw in Exam:' instructions so the student can reproduce them neatly on exam paper.")
                appendLine("- If the uploaded PDF covers a broader chapter, filter strictly to what answers the exact question and every subpart above; discard unrelated topics from other pages of the PDF.")
            }
        }
    }
}
