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
    val vivaPearls: List<String> = emptyList()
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
                        "heading" to Schema.string(description = "Numbered MBBS University Exam heading (e.g. '1. Definition', '2. Classification', '3. Etiopathogenesis', '4. Clinical Features', '5. Investigations', '6. Management', '7. Complications')."),
                        "summary" to Schema.string(description = "Exact textbook 1-2 line opening statement or definition ready to write verbatim in a university answer booklet."),
                        "bulletPoints" to Schema.array(
                            items = Schema.string(),
                            description = "Crisp examiner-scoring bullet points with exact anatomical structures, organisms, criteria, and drug regimens."
                        ),
                        "keyTerms" to Schema.array(
                            items = Schema.string(),
                            description = "High-yield keywords/eponyms the student should underline in the exam script."
                        )
                    ),
                    optionalProperties = listOf("summary", "keyTerms")
                ),
                description = "MBBS University Theory Paper answer sections tailored strictly to the question and target marks."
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
                description = "3 to 5 practical & viva examination points."
            )
        ),
        optionalProperties = listOf("comparisonTables", "flowchart", "vivaPearls")
    )

    private fun createStructuredNoteModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = noteSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryNoteModel by lazy {
        createStructuredNoteModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackNoteModel by lazy {
        createStructuredNoteModel(modelName = "gemini-3.1-flash-lite", level = ThinkingLevel.MINIMAL)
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

    private suspend fun generateStructuredNoteJson(
        promptText: String? = null,
        multimodalInput: com.google.firebase.ai.type.Content? = null
    ): String {
        suspend fun streamFrom(model: GenerativeModel): String {
            val buffer = StringBuilder()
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
            return buffer.toString()
        }

        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) { streamFrom(primaryNoteModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary note model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to gemini-3.1-flash-lite", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { streamFrom(fallbackNoteModel) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary note model hit transient failure; failing over to gemini-3.1-flash-lite", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { streamFrom(fallbackNoteModel) }
        }
    }

    suspend fun generateSmartExamNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): Result<GeneratedSmartNotePayload> {
        return try {
            val prompt = buildSmartNotePrompt(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption
            )
            val rawJson = generateStructuredNoteJson(promptText = prompt)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response."))
            }

            val payload = parseSmartNotePayload(rawJson)
            if (payload.examSections.isEmpty()) {
                return Result.failure(IllegalStateException("Generated note had no exam sections."))
            }
            Result.success(payload)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Smart note generation timed out", e)
            Result.failure(
                IllegalStateException("Generation timed out after 60 seconds. Please retry.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Smart note generation failed", e)
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: "Failed to generate Smart Exam Note via Firebase AI Logic."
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
            val rawJson = generateStructuredNoteJson(multimodalInput = multimodalInput)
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
                    e.localizedMessage ?: "Failed to synthesize Smart Exam Note from the uploaded PDF."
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
            val rawJson = generateStructuredNoteJson(multimodalInput = multimodalInput)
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
                    e.localizedMessage ?: "Failed to synthesize Smart Exam Note from the selected PDF pages."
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
                    e.localizedMessage ?: "Failed to generate medical illustration."
                )
            )
        }
    }

    fun parseSmartNotePayload(rawJson: String): GeneratedSmartNotePayload {
        return json.decodeFromString(GeneratedSmartNotePayload.serializer(), rawJson)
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
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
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

        private fun marksGuidanceFor(marksOption: ExamMarksOption): String = when (marksOption) {
            ExamMarksOption.TWO -> "2 Marks VSAQ (2–3 crisp headings or exact 2-line definition + 3–4 scoring points, ~70–100 words in Level 3)."
            ExamMarksOption.THREE -> "3 Marks SAQ (3 tight numbered headings with examiner keywords + compact diagram, ~140–180 words in Level 3)."
            ExamMarksOption.FIVE -> "5 Marks SAQ (4–6 numbered MBBS university headings, classification/mechanism, labelled diagram & table if useful, ~280–380 words)."
            ExamMarksOption.TEN -> "10 Marks LAQ (6–9 numbered university headings: Definition, Classification, Etiology/Risk Factors, Pathogenesis, Clinical Features, Investigations, Stepwise Management, Complications + labelled diagram & comparison table, ~600–800 words)."
            ExamMarksOption.FIFTEEN -> "15 Marks Essay LAQ (8–11 numbered comprehensive headings covering full classification, pathophysiologic cascade, diagnostic criteria, differential diagnosis, stepwise medical/surgical management with doses, complications & prevention + 2 diagrams & comparison table, ~850–1150 words)."
        }

        fun buildSmartNotePrompt(
            question: QuestionItem,
            subjectName: String,
            chapterTitle: String,
            marksOption: ExamMarksOption
        ): String {
            val lengthGuidance = marksGuidanceFor(marksOption)

            return buildString {
                appendLine("You are a senior Indian MBBS university examiner & medical educator preparing model theory answer scripts (aligned with NMC CBME, MUHS, RGUHS, NTRUHS, and standard textbooks like Park, Khurana, Dhingra, Reddy).")
                appendLine("Target Subject: $subjectName")
                appendLine("Chapter: $chapterTitle")
                appendLine("Question Format: ${question.questionType.label}")
                if (question.originalStarMark.isNotEmpty()) {
                    appendLine("Times Medico Importance: ${question.originalStarMark}")
                }
                appendLine("Exact Question: ${question.originalText}")
                if (!question.remarks.isNullOrBlank()) {
                    appendLine("Additional Exam Focus Remark: ${question.remarks}")
                }
                appendLine("Target Length & Marks: $lengthGuidance")
                appendLine()
                appendLine("Mandatory MBBS University Exam Model Rules:")
                appendLine("1. Do NOT promise guaranteed full marks.")
                appendLine("2. LEVEL 1 (level1Understand): Explain the core concept in plain, clear English and unpack medical jargon without dropping scientific accuracy.")
                appendLine("3. LEVEL 2 (level2Learn): Complete conceptual & clinical correlation covering mechanisms, classifications, and why diagnostic/treatment steps work.")
                appendLine("4. LEVEL 3 (examSections — Indian MBBS University Theory Script Model):")
                appendLine("   - Use numbered headings (e.g. '1. Definition', '2. Classification', '3. Etiopathogenesis', '4. Clinical Features', '5. Investigations', '6. Management', '7. Complications') selecting ONLY headings relevant to this question.")
                appendLine("   - Open definitions with exact 1–2 line textbook phrasing.")
                appendLine("   - Write crisp, point-wise answers (not vague essays) using exact anatomical structures, pathogens, staging criteria, and specific first-line drugs/surgeries.")
                appendLine("   - Populate 'keyTerms' with 2–4 high-yield words/eponyms per section that students must underline in the exam booklet.")
                appendLine("5. COMPULSORY Labelled Diagrams (diagrams): NEVER return an empty diagrams list. Always provide 1–2 medically accurate labelled diagram blueprints (4–7 concise node labels <= 5 words each, directional edges, and anatomical/pathological role colors). Begin each diagram caption with 'Draw in Exam:' explaining exactly what neat labelled sketch to draw in the university paper.")
                appendLine("6. Flowcharts & Comparison Tables: Include stepwise pathogenesis/management flowcharts and comparison/staging tables whenever they boost exam presentation.")
                appendLine("7. Answer EVERY sub-part of the question (e.g., A/B/C/D or a/b/c) explicitly.")
            }
        }

        fun buildPdfStudyNotePrompt(
            question: QuestionItem,
            subjectName: String,
            chapterTitle: String,
            marksOption: ExamMarksOption
        ): String {
            val basePrompt = buildSmartNotePrompt(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption
            )
            return buildString {
                appendLine(basePrompt)
                appendLine()
                appendLine("USER-UPLOADED STUDY PDF INSTRUCTIONS (CRITICAL):")
                appendLine("- Use the attached study notes PDF (such as coaching/Marrow notes, class handouts, or textbook pages) as your primary reference for facts, classifications, clinical pearls, drug regimens, and diagram labels relevant to this exact question.")
                appendLine("- Synthesize ORIGINAL Indian MBBS University Theory Exam Model answers in clean structured prose and bullet points — NEVER copy copyrighted sentences or proprietary branding verbatim from the PDF.")
                appendLine("- Convert any relevant diagrams, schematics, or algorithms visible in the PDF into clean labelled diagram blueprints ('diagrams') with 'Draw in Exam:' instructions so the student can reproduce them neatly on exam paper.")
                appendLine("- If the uploaded PDF covers a broader chapter, filter strictly to what answers the exact question above, and fill standard MBBS university exam sections cleanly.")
            }
        }
    }
}
