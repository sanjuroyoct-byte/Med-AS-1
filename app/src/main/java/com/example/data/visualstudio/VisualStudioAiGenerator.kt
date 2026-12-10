package com.example.data.visualstudio

import android.content.Context
import android.util.Log
import com.example.data.ai.enrichAppCheckErrorMessage
import com.example.data.ai.ensureAppCheckReadyForAi
import com.example.domain.visualstudio.VisualClinicalExample
import com.example.domain.visualstudio.VisualComparisonTable
import com.example.domain.visualstudio.VisualDiagramAsset
import com.example.domain.visualstudio.VisualDiagramLabel
import com.example.domain.visualstudio.VisualDiagramSource
import com.example.domain.visualstudio.VisualExamAnswers
import com.example.domain.visualstudio.VisualFlashcard
import com.example.domain.visualstudio.VisualFlowStep
import com.example.domain.visualstudio.VisualFlowchart
import com.example.domain.visualstudio.VisualMemoryBooster
import com.example.domain.visualstudio.VisualMnemonic
import com.example.domain.visualstudio.VisualRecallQuestion
import com.example.domain.visualstudio.VisualStudioTopicPackage
import com.example.domain.visualstudio.VisualSubjectTrack
import com.example.domain.visualstudio.VisualTermExplanation
import com.example.domain.visualstudio.VisualWorkflowStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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

@Serializable
private data class AiVisualPackageDto(
    val easyExplanationSummary: String = "",
    val keyConcepts: List<String> = emptyList(),
    val difficultTerms: List<VisualTermExplanation> = emptyList(),
    val diagramTitle: String = "",
    val diagramCaption: String = "",
    val diagramType: String = "ANATOMY_SCHEMATIC",
    val diagramSvg: String = "",
    val diagramLabels: List<VisualDiagramLabel> = emptyList(),
    val flowchartTitle: String = "",
    val flowchartSubtitle: String = "",
    val flowchartSteps: List<VisualFlowStep> = emptyList(),
    val tables: List<VisualComparisonTable> = emptyList(),
    val mnemonics: List<VisualMnemonic> = emptyList(),
    val memoryHooks: List<String> = emptyList(),
    val examKeywords: List<String> = emptyList(),
    val clinicalSummary: String = "",
    val clinicalExamples: List<VisualClinicalExample> = emptyList(),
    val twoMarkAnswer: String = "",
    val fiveMarkAnswer: String = "",
    val tenMarkAnswer: String = "",
    val examinerTip: String = "",
    val flashcards: List<VisualFlashcard> = emptyList(),
    val recallQuestions: List<VisualRecallQuestion> = emptyList(),
    val textbookReference: String = ""
)

class VisualStudioAiGenerator(
    private val context: Context?
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val visualStudioSchema = Schema.obj(
        properties = mapOf(
            "easyExplanationSummary" to Schema.string(description = "Simple, clear, medically accurate 3-4 sentence overview in plain English."),
            "keyConcepts" to Schema.array(items = Schema.string()),
            "difficultTerms" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "term" to Schema.string(),
                        "simpleMeaning" to Schema.string()
                    )
                )
            ),
            "diagramTitle" to Schema.string(),
            "diagramCaption" to Schema.string(),
            "diagramType" to Schema.string(),
            "diagramSvg" to Schema.string(
                description = "Clean, original educational SVG schematic (<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 640 360'>...</svg>) with clear non-overlapping labels, simple accurate vector primitives, and zero scripts."
            ),
            "diagramLabels" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "marker" to Schema.string(),
                        "label" to Schema.string(),
                        "explanation" to Schema.string()
                    )
                )
            ),
            "flowchartTitle" to Schema.string(),
            "flowchartSubtitle" to Schema.string(),
            "flowchartSteps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "title" to Schema.string(),
                        "detail" to Schema.string(),
                        "badge" to Schema.string(),
                        "branchLabel" to Schema.string()
                    ),
                    optionalProperties = listOf("id", "badge", "branchLabel")
                )
            ),
            "tables" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "title" to Schema.string(),
                        "subtitle" to Schema.string(),
                        "headers" to Schema.array(items = Schema.string()),
                        "rows" to Schema.array(items = Schema.array(items = Schema.string())),
                        "takeawayNote" to Schema.string()
                    ),
                    optionalProperties = listOf("id", "subtitle", "takeawayNote")
                )
            ),
            "mnemonics" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "code" to Schema.string(),
                        "expansion" to Schema.string()
                    )
                )
            ),
            "memoryHooks" to Schema.array(items = Schema.string()),
            "examKeywords" to Schema.array(items = Schema.string()),
            "clinicalSummary" to Schema.string(),
            "clinicalExamples" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "vignette" to Schema.string(),
                        "bedsideClue" to Schema.string(),
                        "clinicalAction" to Schema.string()
                    )
                )
            ),
            "twoMarkAnswer" to Schema.string(),
            "fiveMarkAnswer" to Schema.string(),
            "tenMarkAnswer" to Schema.string(),
            "examinerTip" to Schema.string(),
            "flashcards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "front" to Schema.string(),
                        "back" to Schema.string(),
                        "tag" to Schema.string()
                    ),
                    optionalProperties = listOf("id", "tag")
                )
            ),
            "recallQuestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "question" to Schema.string(),
                        "answer" to Schema.string(),
                        "hint" to Schema.string()
                    ),
                    optionalProperties = listOf("id", "hint")
                )
            ),
            "textbookReference" to Schema.string()
        )
    )

    suspend fun generateVisualModule(
        packageId: String,
        subjectId: String,
        subjectName: String,
        chapterId: String,
        chapterTitle: String,
        topicId: String,
        topicTitle: String,
        exactQuestionId: String = "",
        exactQuestionText: String = "",
        actorUid: String = ""
    ): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val track = VisualSubjectTrack.fromSubjectIdOrName(subjectId, subjectName)
        val textbookDefault = track?.textbookRef ?: "Standard NMC-Recommended Indian MBBS Textbook"

        val prompt = buildString {
            appendLine("YOU ARE A SENIOR 3RD-YEAR INDIAN MBBS MEDICAL EDUCATOR (NMC / CBME STANDARD).")
            appendLine("Create an original, medically accurate, student-friendly VISUAL LEARNING STUDIO study module STRICTLY for the exact assigned syllabus topic below.")
            appendLine()
            appendLine("EXACT ASSIGNED TOPIC (DO NOT MIX ANY UNRELATED CHAPTER OR TOPIC):")
            appendLine("- Subject: $subjectName")
            appendLine("- Chapter: $chapterTitle")
            appendLine("- Topic: $topicTitle")
            if (exactQuestionText.isNotBlank()) {
                appendLine("- Exact University Question: $exactQuestionText")
            }
            appendLine("- Standard Textbook Grounding: $textbookDefault")
            appendLine()
            appendLine("MANDATORY SAFETY & ACCURACY RULES:")
            appendLine("1. NEVER invent anatomical structures, fake labels, fake surgical steps, fake drug dosages, or unverified medical facts.")
            appendLine("2. Create 100% ORIGINAL educational content — never copy copyrighted coaching notes.")
            appendLine("3. Keep explanations crisp, easy to understand, and medically precise without omitting key exam facts.")
            appendLine("4. Generate ALL 8 SECTIONS thoroughly:")
            appendLine("   (1) EASY EXPLANATION: Simple plain-English summary + 4-6 crisp keyConcepts + 3-5 difficultTerms explained simply.")
            appendLine("   (2) VISUAL DIAGRAM (diagramSvg + diagramLabels): Write a clean, original, minimal educational SVG schematic with viewBox=\"0 0 640 360\", background rect fill=\"#FAF9F6\", classic academic colors (#1B365D navy, #1D6A5B sage, #9A6623 brass, #9F2B2B crimson), clean non-overlapping <text> labels (font-size 11-14), leader lines, and NO <script> or external URLs. Include numbered diagramLabels explaining every callout.")
            appendLine("   (3) FLOWCHART: 4-6 sequential steps converting pathogenesis, mechanism, classification, or clinical management into a clear step-by-step pathway.")
            appendLine("   (4) CLASSIFICATION TABLES: 1-2 clean comparison or classification tables (exact headers + rows + takeawayNote).")
            appendLine("   (5) MEMORY BOOSTER: 1-3 genuine mnemonics, 3-5 crisp one-line memoryHooks (m/c, IOC, DOC), and 6-10 high-yield examKeywords.")
            appendLine("   (6) CLINICAL CONNECTION: Concise clinicalSummary + 1-2 realistic Indian OPD/ward clinicalExamples (vignette, bedsideClue, clinicalAction).")
            appendLine("   (7) EXAM ANSWERS: Full university-ready twoMarkAnswer, fiveMarkAnswer, and tenMarkAnswer tailored strictly to this exact topic/question, formatted with numbered headings and **bold** medical terms, plus examinerTip.")
            appendLine("   (8) ACTIVE RECALL: 4-5 high-yield flashcards (front/back) and 2-3 short recallQuestions (question/answer/hint).")
            appendLine("Return ONLY valid JSON matching the schema.")
        }

        val rawJson = callAiJson(content(role = "user") { text(prompt) })
        val dto = json.decodeFromString(AiVisualPackageDto.serializer(), extractJsonObject(rawJson))

        val svgCheck = SvgDiagramSanitizer.sanitizeAndValidate(dto.diagramSvg)
        val diagramAsset = VisualDiagramAsset(
            id = "diag_ai_${packageId.takeLast(12)}",
            title = dto.diagramTitle.ifBlank { "$topicTitle — Educational Schematic" },
            caption = dto.diagramCaption.ifBlank { "AI-generated educational schematic for $topicTitle. Flagged for Admin verification." },
            diagramType = dto.diagramType.ifBlank { "ANATOMY_SCHEMATIC" },
            svgContent = if (svgCheck.isValid) svgCheck.sanitizedSvg else "",
            labels = dto.diagramLabels.mapIndexed { idx, l ->
                l.copy(marker = l.marker.ifBlank { "${idx + 1}" })
            },
            source = VisualDiagramSource.AI_GENERATED_UNVERIFIED,
            isVerified = false,
            flaggedForReview = true,
            reviewNote = if (svgCheck.isValid) {
                "AI-generated SVG schematic — Flagged for Admin review before authoritative publication."
            } else {
                "AI schematic could not be auto-verified (${svgCheck.issues.joinToString("; ")}). Flagged for Admin review/upload."
            }
        )

        val flowchart = VisualFlowchart(
            id = "fc_ai_${packageId.takeLast(12)}",
            title = dto.flowchartTitle.ifBlank { "$topicTitle — Step-by-Step Pathway" },
            subtitle = dto.flowchartSubtitle.ifBlank { "Visual mechanism & clinical sequence" },
            steps = dto.flowchartSteps.mapIndexed { idx, s ->
                s.copy(id = s.id.ifBlank { "step_${idx + 1}" })
            }
        )

        VisualStudioTopicPackage(
            packageId = packageId,
            subjectId = subjectId,
            subjectName = subjectName,
            chapterId = chapterId,
            chapterTitle = chapterTitle,
            topicId = topicId,
            topicTitle = topicTitle,
            linkedQuestionId = exactQuestionId,
            linkedQuestionText = exactQuestionText,
            easyExplanationSummary = dto.easyExplanationSummary.trim(),
            keyConcepts = dto.keyConcepts.map { it.trim() }.filter { it.isNotBlank() },
            difficultTerms = dto.difficultTerms.filter { it.term.isNotBlank() },
            diagrams = listOf(diagramAsset),
            flowcharts = if (flowchart.steps.isNotEmpty()) listOf(flowchart) else emptyList(),
            classificationTables = dto.tables.mapIndexed { idx, t ->
                t.copy(id = t.id.ifBlank { "tbl_${idx + 1}" })
            }.filter { it.headers.isNotEmpty() && it.rows.isNotEmpty() },
            memoryBooster = VisualMemoryBooster(
                mnemonics = dto.mnemonics.filter { it.code.isNotBlank() || it.expansion.isNotBlank() },
                memoryHooks = dto.memoryHooks.map { it.trim() }.filter { it.isNotBlank() },
                examKeywords = dto.examKeywords.map { it.trim() }.filter { it.isNotBlank() }
            ),
            clinicalSummary = dto.clinicalSummary.trim(),
            clinicalExamples = dto.clinicalExamples.filter { it.vignette.isNotBlank() },
            examAnswers = VisualExamAnswers(
                exactQuestionPrompt = exactQuestionText.ifBlank { "Discuss $topicTitle ($chapterTitle) in detail." },
                twoMarkAnswer = dto.twoMarkAnswer.trim(),
                fiveMarkAnswer = dto.fiveMarkAnswer.trim(),
                tenMarkAnswer = dto.tenMarkAnswer.trim(),
                examinerTip = dto.examinerTip.trim()
            ),
            flashcards = dto.flashcards.mapIndexed { idx, c ->
                c.copy(id = c.id.ifBlank { "card_${idx + 1}" })
            }.filter { it.front.isNotBlank() && it.back.isNotBlank() },
            recallQuestions = dto.recallQuestions.mapIndexed { idx, q ->
                q.copy(id = q.id.ifBlank { "rq_${idx + 1}" })
            }.filter { it.question.isNotBlank() && it.answer.isNotBlank() },
            textbookReference = dto.textbookReference.trim().ifBlank { textbookDefault },
            workflowStatus = VisualWorkflowStatus.NEEDS_REVIEW,
            hasUnverifiedDiagrams = true,
            isCuratedSeed = false,
            adminReviewerNote = "Generated by AI — awaiting Admin verification of diagrams and labels.",
            createdByUid = actorUid,
            versionNumber = 1,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    private data class ModelAttempt(
        val modelName: String,
        val thinkingLevel: ThinkingLevel?,
        val useSchema: Boolean,
        val timeoutMs: Long
    )

    private suspend fun callAiJson(input: Content): String {
        ensureAppCheckReadyForAi(context, forceRefresh = false)
        val attempts = listOf(
            ModelAttempt("gemini-4-hydrogen", ThinkingLevel.LOW, useSchema = true, timeoutMs = 110_000L),
            ModelAttempt("gemini-3.1-flash-lite", ThinkingLevel.MINIMAL, useSchema = true, timeoutMs = 85_000L),
            ModelAttempt("gemini-2.5-flash", null, useSchema = true, timeoutMs = 85_000L),
            ModelAttempt("gemini-4-hydrogen", ThinkingLevel.LOW, useSchema = false, timeoutMs = 110_000L),
            ModelAttempt("gemini-2.5-flash", null, useSchema = false, timeoutMs = 85_000L)
        )
        val errors = mutableListOf<String>()
        var lastError: Exception? = null
        var refreshed = false

        for (attempt in attempts) {
            try {
                val raw = streamModelJson(attempt, input)
                val cleaned = extractJsonObject(raw)
                if (cleaned.startsWith("{") && cleaned.endsWith("}")) {
                    return cleaned
                }
                throw IllegalStateException("Incomplete JSON returned by ${attempt.modelName}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val lower = e.localizedMessage.orEmpty().lowercase()
                if ("app check" in lower && !refreshed) {
                    refreshed = true
                    ensureAppCheckReadyForAi(context, forceRefresh = true)
                    try {
                        val retryRaw = streamModelJson(attempt, input)
                        val cleaned = extractJsonObject(retryRaw)
                        if (cleaned.startsWith("{") && cleaned.endsWith("}")) return cleaned
                    } catch (retryErr: CancellationException) {
                        throw retryErr
                    } catch (retryErr: Exception) {
                        throw IllegalStateException(
                            enrichAppCheckErrorMessage(retryErr.localizedMessage ?: e.localizedMessage),
                            retryErr
                        )
                    }
                }
                lastError = e
                val msg = enrichAppCheckErrorMessage(e.localizedMessage)?.replace("\n", " ")?.take(180)
                    ?: e::class.simpleName.orEmpty()
                errors.add("${attempt.modelName}: $msg")
                Log.w(TAG, "Visual Studio AI attempt failed (${attempt.modelName}): $msg", e)
                if ("app check" in lower) break
            }
        }
        throw IllegalStateException(
            errors.firstOrNull() ?: lastError?.localizedMessage ?: "Visual Learning Studio AI generation failed.",
            lastError
        )
    }

    private suspend fun streamModelJson(attempt: ModelAttempt, input: Content): String {
        val model = Firebase.ai.generativeModel(
            modelName = attempt.modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                maxOutputTokens = if (attempt.modelName.contains("2.5")) 8192 else 16384
                if (attempt.useSchema) {
                    responseSchema = visualStudioSchema
                }
                if (attempt.thinkingLevel != null) {
                    thinkingConfig = thinkingConfig { thinkingLevel = attempt.thinkingLevel }
                }
            }
        )
        return withTimeout(attempt.timeoutMs) {
            val sb = StringBuilder()
            try {
                model.generateContentStream(input).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
            } catch (streamErr: CancellationException) {
                throw streamErr
            } catch (streamErr: Exception) {
                val partial = sb.toString().trim()
                val partialValid = partial.isNotBlank() && runCatching {
                    json.parseToJsonElement(extractJsonObject(partial))
                }.isSuccess
                if (partialValid) return@withTimeout partial
                return@withTimeout model.generateContent(input).text.orEmpty()
            }
            val result = sb.toString().trim()
            val resultValid = result.isNotBlank() && runCatching {
                json.parseToJsonElement(extractJsonObject(result))
            }.isSuccess
            if (resultValid) result else model.generateContent(input).text.orEmpty()
        }
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    private companion object {
        const val TAG = "VisualStudioAiGen"
    }
}
