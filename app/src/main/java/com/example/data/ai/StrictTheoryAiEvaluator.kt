package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.pdf.LargePdfPageExtractor
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.QuestionAiEvaluation
import com.example.domain.model.RubricComponentScore
import com.example.domain.model.RubricCriterion
import com.example.domain.model.StudentQuestionAnswer
import com.example.domain.model.TheoryQuestionType
import com.example.domain.model.UploadedSheetPage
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.util.UUID
import kotlin.math.roundToInt

@Serializable
private data class GeneratedRubricDto(
    val title: String = "",
    val maxMarks: Double = 1.0,
    val expectedPoints: List<String> = emptyList()
)

@Serializable
private data class GeneratedQuestionDto(
    val questionText: String = "",
    val questionType: String = "SHORT_ANSWER",
    val subjectName: String = "",
    val chapterTitle: String = "",
    val topicTitle: String = "",
    val maxMarks: Int = 5,
    val rubric: List<GeneratedRubricDto> = emptyList(),
    val modelAnswer: String = "",
    val textbookReference: String = ""
)

@Serializable
private data class GeneratedQuestionSetDto(
    val questions: List<GeneratedQuestionDto> = emptyList()
)

@Serializable
private data class EvaluatedRubricDto(
    val criterionTitle: String = "",
    val maxMarks: Double = 0.0,
    val awardedMarks: Double = 0.0,
    val justification: String = ""
)

@Serializable
private data class EvaluatedQuestionDto(
    val questionId: String = "",
    val aiMarksAwarded: Double = 0.0,
    val rubricBreakdown: List<EvaluatedRubricDto> = emptyList(),
    val correctPoints: List<String> = emptyList(),
    val equivalentWordingAccepted: List<String> = emptyList(),
    val missingPoints: List<String> = emptyList(),
    val incorrectStatements: List<String> = emptyList(),
    val contradictions: List<String> = emptyList(),
    val irrelevantContent: List<String> = emptyList(),
    val detailedExplanation: String = "",
    val deductionExplanation: String = "",
    val modelAnswer: String = "",
    val textbookReference: String = "",
    val improvementSuggestions: List<String> = emptyList(),
    val extractedHandwrittenText: String = "",
    val unreadableFlags: List<String> = emptyList(),
    val needsClearerImage: Boolean = false,
    val uncertainJudgments: List<String> = emptyList(),
    val medicalTerminologyNote: String = ""
)

@Serializable
private data class EvaluationReportDto(
    val overallSummary: String = "",
    val pageOrderVerified: Boolean = true,
    val unreadableImageWarning: Boolean = false,
    val questionEvaluations: List<EvaluatedQuestionDto> = emptyList()
)

class StrictTheoryAiEvaluator(
    private val context: Context?
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val questionGenSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "questionText" to Schema.string(),
                        "questionType" to Schema.string(),
                        "subjectName" to Schema.string(),
                        "chapterTitle" to Schema.string(),
                        "topicTitle" to Schema.string(),
                        "maxMarks" to Schema.integer(),
                        "rubric" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "title" to Schema.string(),
                                    "maxMarks" to Schema.double(),
                                    "expectedPoints" to Schema.array(items = Schema.string())
                                )
                            )
                        ),
                        "modelAnswer" to Schema.string(),
                        "textbookReference" to Schema.string()
                    )
                )
            )
        )
    )

    private val evaluationSchema = Schema.obj(
        properties = mapOf(
            "overallSummary" to Schema.string(),
            "pageOrderVerified" to Schema.boolean(),
            "unreadableImageWarning" to Schema.boolean(),
            "questionEvaluations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "questionId" to Schema.string(),
                        "aiMarksAwarded" to Schema.double(),
                        "rubricBreakdown" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "criterionTitle" to Schema.string(),
                                    "maxMarks" to Schema.double(),
                                    "awardedMarks" to Schema.double(),
                                    "justification" to Schema.string()
                                )
                            )
                        ),
                        "correctPoints" to Schema.array(items = Schema.string()),
                        "equivalentWordingAccepted" to Schema.array(items = Schema.string()),
                        "missingPoints" to Schema.array(items = Schema.string()),
                        "incorrectStatements" to Schema.array(items = Schema.string()),
                        "contradictions" to Schema.array(items = Schema.string()),
                        "irrelevantContent" to Schema.array(items = Schema.string()),
                        "detailedExplanation" to Schema.string(),
                        "deductionExplanation" to Schema.string(),
                        "modelAnswer" to Schema.string(),
                        "textbookReference" to Schema.string(),
                        "improvementSuggestions" to Schema.array(items = Schema.string()),
                        "extractedHandwrittenText" to Schema.string(),
                        "unreadableFlags" to Schema.array(items = Schema.string()),
                        "needsClearerImage" to Schema.boolean(),
                        "uncertainJudgments" to Schema.array(items = Schema.string()),
                        "medicalTerminologyNote" to Schema.string()
                    )
                )
            )
        )
    )

    suspend fun generateDailyTheoryQuestions(
        topics: List<DailyScheduleTopic>,
        questionCount: Int,
        totalMarks: Int,
        allowedTypes: List<TheoryQuestionType>,
        previouslyAskedStems: List<String> = emptyList()
    ): List<AssessmentQuestion> = withContext(Dispatchers.IO) {
        if (topics.isEmpty()) return@withContext emptyList()
        val safeCount = questionCount.coerceIn(1, 20)
        val safeTypes = allowedTypes.ifEmpty { listOf(TheoryQuestionType.SHORT_ANSWER, TheoryQuestionType.STRUCTURED) }
        val marksDistribution = distributeMarks(safeCount, totalMarks.coerceAtLeast(safeCount))

        val prompt = buildString {
            appendLine("You are a Senior Indian MBBS University Examiner (CBME / NMC curriculum).")
            appendLine("Generate EXACTLY $safeCount MBBS university-grade theory examination questions strictly scoped ONLY to the following scheduled topics for today.")
            appendLine("CRITICAL CONSTRAINT: Do NOT introduce any unrelated chapter or topic outside this list.")
            appendLine()
            appendLine("ASSIGNED TOPICS FOR TODAY:")
            topics.forEachIndexed { idx, t ->
                val sub = if (t.subtopics.isNotEmpty()) " | Subtopics: ${t.subtopics.joinToString(", ")}" else ""
                appendLine("${idx + 1}. Subject: ${t.subjectName} | Chapter: ${t.chapterTitle} | Topic: ${t.topicTitle}$sub")
            }
            appendLine()
            appendLine("REQUIRED CONFIGURATION:")
            appendLine("- Exact question count: $safeCount")
            appendLine("- Exact total marks: $totalMarks")
            appendLine("- Exact marks per question in order: ${marksDistribution.joinToString(", ")}")
            appendLine("- Allowed questionType values (use exact enum names): ${safeTypes.joinToString(", ") { it.name }}")
            appendLine("- Assess conceptual understanding, clinical application, clinical reasoning, and factual medical knowledge.")
            appendLine("- For each question, provide an explicit marking rubric whose criterion maxMarks sum EXACTLY to that question's maxMarks.")
            appendLine("- Ground model answers and textbookReference in standard Indian MBBS textbooks (Park for PSM/Community Medicine, Reddy/Bardale for FMT with Indian legal provisions BNS/BNSS/BSA/IPC, Khurana for Ophthalmology, Dhingra for ENT).")
            if (previouslyAskedStems.isNotEmpty()) {
                appendLine()
                appendLine("AVOID REPEATING THESE PREVIOUSLY ASKED QUESTION STEMS:")
                previouslyAskedStems.takeLast(25).forEach { stem ->
                    appendLine("- ${stem.take(180)}")
                }
            }
        }

        val generated = runCatching {
            val raw = callAiJson(
                schema = questionGenSchema,
                input = content(role = "user") { text(prompt) },
                primaryThinking = ThinkingLevel.LOW
            )
            val parsed = json.decodeFromString(GeneratedQuestionSetDto.serializer(), raw)
            parsed.questions.take(safeCount).mapIndexed { index, dto ->
                val fallbackTopic = topics[index % topics.size]
                val targetMarks = marksDistribution.getOrElse(index) { dto.maxMarks.coerceIn(2, 20) }
                val type = TheoryQuestionType.fromRaw(dto.questionType)
                AssessmentQuestion(
                    id = "q_${UUID.randomUUID().toString().take(8)}_${index + 1}",
                    orderIndex = index,
                    questionText = dto.questionText.trim().ifBlank {
                        buildFallbackStem(fallbackTopic, type, targetMarks)
                    },
                    questionType = type.name,
                    subjectName = dto.subjectName.ifBlank { fallbackTopic.subjectName },
                    chapterTitle = dto.chapterTitle.ifBlank { fallbackTopic.chapterTitle },
                    topicTitle = dto.topicTitle.ifBlank { fallbackTopic.topicTitle },
                    maxMarks = targetMarks,
                    rubric = normalizeRubric(dto.rubric, targetMarks, fallbackTopic.topicTitle),
                    modelAnswer = dto.modelAnswer.trim().ifBlank {
                        buildFallbackModelAnswer(fallbackTopic, targetMarks)
                    },
                    textbookReference = dto.textbookReference.trim().ifBlank {
                        defaultTextbookForSubject(fallbackTopic.subjectName)
                    }
                )
            }
        }.getOrNull()

        if (!generated.isNullOrEmpty()) {
            return@withContext generated
        }

        // Offline / fallback syllabus-grounded generation strictly anchored to today's scheduled topics
        return@withContext List(safeCount) { index ->
            val topic = topics[index % topics.size]
            val type = safeTypes[index % safeTypes.size]
            val marks = marksDistribution[index]
            AssessmentQuestion(
                id = "q_local_${UUID.randomUUID().toString().take(8)}_${index + 1}",
                orderIndex = index,
                questionText = buildFallbackStem(topic, type, marks),
                questionType = type.name,
                subjectName = topic.subjectName,
                chapterTitle = topic.chapterTitle,
                topicTitle = topic.topicTitle,
                maxMarks = marks,
                rubric = defaultRubricForMarks(marks, topic.topicTitle, topic.subtopics),
                modelAnswer = buildFallbackModelAnswer(topic, marks),
                textbookReference = defaultTextbookForSubject(topic.subjectName)
            )
        }
    }

    suspend fun generateFormalExamQuestions(
        subjectName: String,
        topicFocus: String,
        questionCount: Int,
        totalMarks: Int,
        allowedTypes: List<TheoryQuestionType>
    ): List<AssessmentQuestion> = withContext(Dispatchers.IO) {
        val safeCount = questionCount.coerceIn(1, 30)
        val safeTypes = allowedTypes.ifEmpty {
            listOf(TheoryQuestionType.LONG_ANSWER, TheoryQuestionType.SHORT_ANSWER, TheoryQuestionType.CLINICAL_CASE)
        }
        val marksDistribution = distributeMarks(safeCount, totalMarks.coerceAtLeast(safeCount))
        val effectiveFocus = topicFocus.trim().ifBlank { "Core high-yield MBBS university examination syllabus for $subjectName" }

        val prompt = buildString {
            appendLine("You are the Chief Controller of Examinations for an Indian MBBS Medical College (NMC CBME pattern).")
            appendLine("Create an official Formal Theory Examination paper for Subject: $subjectName.")
            appendLine("Syllabus / Topic Focus: $effectiveFocus")
            appendLine("Exact Question Count: $safeCount")
            appendLine("Exact Total Marks: $totalMarks")
            appendLine("Exact Marks per Question in order: ${marksDistribution.joinToString(", ")}")
            appendLine("Allowed questionType enum values: ${safeTypes.joinToString(", ") { it.name }}")
            appendLine("Requirements:")
            appendLine("- Maintain authentic Indian MBBS University examination standard.")
            appendLine("- Include structured sub-parts for LAQs and clinical vignettes for Clinical Case-Based questions.")
            appendLine("- Every question must include an explicit marking rubric summing exactly to maxMarks, a structured modelAnswer, and standard textbookReference (${defaultTextbookForSubject(subjectName)}).")
        }

        val generated = runCatching {
            val raw = callAiJson(
                schema = questionGenSchema,
                input = content(role = "user") { text(prompt) },
                primaryThinking = ThinkingLevel.LOW
            )
            val parsed = json.decodeFromString(GeneratedQuestionSetDto.serializer(), raw)
            parsed.questions.take(safeCount).mapIndexed { index, dto ->
                val targetMarks = marksDistribution.getOrElse(index) { dto.maxMarks.coerceIn(2, 25) }
                val type = TheoryQuestionType.fromRaw(dto.questionType)
                AssessmentQuestion(
                    id = "feq_${UUID.randomUUID().toString().take(8)}_${index + 1}",
                    orderIndex = index,
                    questionText = dto.questionText.trim().ifBlank {
                        "Discuss $effectiveFocus with reference to clinical presentation, diagnostic evaluation, and management in $subjectName ($targetMarks marks)."
                    },
                    questionType = type.name,
                    subjectName = subjectName,
                    chapterTitle = dto.chapterTitle.ifBlank { effectiveFocus.take(80) },
                    topicTitle = dto.topicTitle.ifBlank { effectiveFocus.take(100) },
                    maxMarks = targetMarks,
                    rubric = normalizeRubric(dto.rubric, targetMarks, dto.topicTitle.ifBlank { effectiveFocus }),
                    modelAnswer = dto.modelAnswer.trim().ifBlank {
                        "Structured MBBS university answer covering definition, classification/etiology, clinical features, investigations, and management based on ${defaultTextbookForSubject(subjectName)}."
                    },
                    textbookReference = dto.textbookReference.trim().ifBlank {
                        defaultTextbookForSubject(subjectName)
                    }
                )
            }
        }.getOrNull()

        if (!generated.isNullOrEmpty()) return@withContext generated

        // Offline structured fallback
        return@withContext List(safeCount) { index ->
            val type = safeTypes[index % safeTypes.size]
            val marks = marksDistribution[index]
            val topic = DailyScheduleTopic(
                id = "fe_focus_$index",
                scheduledDateEpochDay = 0L,
                subjectId = subjectName.lowercase().replace(" ", "_"),
                subjectName = subjectName,
                chapterTitle = effectiveFocus.take(80),
                topicTitle = effectiveFocus.take(120)
            )
            AssessmentQuestion(
                id = "feq_local_${UUID.randomUUID().toString().take(8)}_${index + 1}",
                orderIndex = index,
                questionText = buildFallbackStem(topic, type, marks),
                questionType = type.name,
                subjectName = subjectName,
                chapterTitle = effectiveFocus.take(80),
                topicTitle = effectiveFocus.take(120),
                maxMarks = marks,
                rubric = defaultRubricForMarks(marks, effectiveFocus, emptyList()),
                modelAnswer = buildFallbackModelAnswer(topic, marks),
                textbookReference = defaultTextbookForSubject(subjectName)
            )
        }
    }

    suspend fun evaluateSubmission(
        questions: List<AssessmentQuestion>,
        answers: List<StudentQuestionAnswer>,
        generalUploadedSheets: List<UploadedSheetPage>,
        subjectName: String
    ): AssessmentAiEvaluationReport = withContext(Dispatchers.IO) {
        val totalMax = questions.sumOf { it.maxMarks }.toDouble()
        if (questions.isEmpty()) {
            return@withContext AssessmentAiEvaluationReport(
                isProvisional = true,
                evaluatedAtEpochMs = System.currentTimeMillis(),
                totalMaxMarks = 0.0,
                totalAiMarks = 0.0,
                overallSummary = "No questions found in this assessment.",
                pendingOnlineAi = false
            )
        }

        val answerMap = answers.associateBy { it.questionId }
        val allPages = buildList {
            addAll(generalUploadedSheets.sortedBy { it.pageOrder })
            answers.forEach { ans ->
                addAll(ans.attachedPages.sortedBy { it.pageOrder })
            }
        }.distinctBy { "${it.pageOrder}|${it.localUri}|${it.fileName}" }
            .sortedBy { it.pageOrder }

        val loadedImages = mutableListOf<Pair<String, Bitmap>>()
        val loadedPdfs = mutableListOf<Pair<String, ByteArray>>()
        var extractedPageCount = 0

        val appContext = context
        for (page in allPages.take(12)) {
            val isPdf = page.mimeType.equals("application/pdf", ignoreCase = true) ||
                page.fileName.endsWith(".pdf", ignoreCase = true)
            var loaded = false

            if (appContext != null && page.localUri.isNotBlank()) {
                val uri = Uri.parse(page.localUri)
                if (isPdf) {
                    val extracted = runCatching {
                        LargePdfPageExtractor.extractSelectedPages(appContext, uri, 1, 6)
                    }.getOrNull()
                    if (extracted != null && extracted.isSuccess) {
                        val bmps = extracted.getOrDefault(emptyList())
                        if (bmps.isNotEmpty()) {
                            bmps.forEachIndexed { idx, bmp ->
                                loadedImages.add("Sheet #${page.pageOrder} (${page.fileName} - PDF p.${idx + 1})" to bmp)
                                extractedPageCount++
                            }
                            loaded = true
                        }
                    }
                    if (!loaded) {
                        runCatching {
                            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                                val bytes = stream.readBytes()
                                if (bytes.isNotEmpty() && bytes.size <= 12 * 1024 * 1024) {
                                    loadedPdfs.add("Sheet #${page.pageOrder} (${page.fileName})" to bytes)
                                    extractedPageCount++
                                    loaded = true
                                }
                            }
                        }
                    }
                } else {
                    decodeScaledBitmap(appContext, uri)?.let { bmp ->
                        loadedImages.add("Sheet #${page.pageOrder} (${page.fileName})" to bmp)
                        extractedPageCount++
                        loaded = true
                    }
                }
            }

            // Cross-device fallback: when Admin runs AI Evaluation on another phone, fetch sheet from cloud downloadUrl
            if (!loaded && page.downloadUrl.startsWith("https://")) {
                val remoteBytes = runCatching {
                    URL(page.downloadUrl).openStream().use { it.readBytes() }
                }.getOrNull()
                if (remoteBytes != null && remoteBytes.isNotEmpty() && remoteBytes.size <= 12 * 1024 * 1024) {
                    if (isPdf) {
                        var extractedFromTemp = false
                        if (appContext != null) {
                            val tmpFile = runCatching {
                                File.createTempFile("ai_eval_pdf_", ".pdf", appContext.cacheDir).apply {
                                    writeBytes(remoteBytes)
                                }
                            }.getOrNull()
                            if (tmpFile != null) {
                                try {
                                    val res = LargePdfPageExtractor.extractSelectedPages(appContext, Uri.fromFile(tmpFile), 1, 6)
                                    val bmps = res.getOrDefault(emptyList())
                                    if (bmps.isNotEmpty()) {
                                        bmps.forEachIndexed { idx, bmp ->
                                            loadedImages.add("Sheet #${page.pageOrder} (${page.fileName} - PDF p.${idx + 1})" to bmp)
                                            extractedPageCount++
                                        }
                                        extractedFromTemp = true
                                    }
                                } finally {
                                    runCatching { tmpFile.delete() }
                                }
                            }
                        }
                        if (!extractedFromTemp) {
                            loadedPdfs.add("Sheet #${page.pageOrder} (${page.fileName})" to remoteBytes)
                            extractedPageCount++
                        }
                    } else {
                        decodeScaledBitmapFromBytes(remoteBytes)?.let { bmp ->
                            loadedImages.add("Sheet #${page.pageOrder} (${page.fileName})" to bmp)
                            extractedPageCount++
                        }
                    }
                }
            }
        }

        val prompt = buildStrictEvaluationPrompt(
            questions = questions,
            answerMap = answerMap,
            subjectName = subjectName,
            sheetLabels = loadedImages.map { it.first } + loadedPdfs.map { it.first }
        )

        val input = content(role = "user") {
            loadedImages.forEach { (label, bmp) ->
                text("HANDWRITTEN ANSWER PAGE — $label:")
                image(bmp)
            }
            loadedPdfs.forEach { (label, pdfBytes) ->
                text("HANDWRITTEN ANSWER PDF — $label:")
                inlineData(pdfBytes, "application/pdf")
            }
            text(prompt)
        }

        return@withContext try {
            val rawJson = callAiJson(
                schema = evaluationSchema,
                input = input,
                primaryThinking = ThinkingLevel.LOW
            )
            val dto = json.decodeFromString(EvaluationReportDto.serializer(), rawJson)
            val dtoById = dto.questionEvaluations.associateBy { it.questionId }

            val evaluatedQuestions = questions.mapIndexed { idx, q ->
                val match = dtoById[q.id] ?: dto.questionEvaluations.getOrNull(idx)
                val qMax = q.maxMarks.toDouble()
                if (match == null) {
                    QuestionAiEvaluation(
                        questionId = q.id,
                        questionText = q.questionText,
                        maxMarks = qMax,
                        aiMarksAwarded = 0.0,
                        missingPoints = listOf("No scorable answer detected for this question."),
                        deductionExplanation = "Question left unanswered or not mapped in uploaded pages.",
                        modelAnswer = q.modelAnswer,
                        textbookReference = q.textbookReference.ifBlank { defaultTextbookForSubject(q.subjectName) },
                        uncertainJudgments = listOf("AI returned no structured section for Q${idx + 1}; administrator manual verification recommended.")
                    )
                } else {
                    val sanitizedRubric = if (match.rubricBreakdown.isNotEmpty()) {
                        match.rubricBreakdown.map { rc ->
                            val rMax = rc.maxMarks.coerceIn(0.0, qMax)
                            RubricComponentScore(
                                criterionTitle = rc.criterionTitle.ifBlank { "Rubric Component" },
                                maxMarks = roundHalf(rMax),
                                awardedMarks = roundHalf(rc.awardedMarks.coerceIn(0.0, rMax)),
                                justification = rc.justification.trim()
                            )
                        }
                    } else {
                        q.rubric.map { r ->
                            RubricComponentScore(
                                criterionTitle = r.title,
                                maxMarks = roundHalf(r.maxMarks),
                                awardedMarks = 0.0,
                                justification = "See overall question justification."
                            )
                        }
                    }

                    val awarded = roundHalf(match.aiMarksAwarded.coerceIn(0.0, qMax))
                    QuestionAiEvaluation(
                        questionId = q.id,
                        questionText = q.questionText,
                        maxMarks = qMax,
                        aiMarksAwarded = awarded,
                        rubricBreakdown = sanitizedRubric,
                        correctPoints = match.correctPoints.map { it.trim() }.filter { it.isNotBlank() },
                        equivalentWordingAccepted = match.equivalentWordingAccepted.map { it.trim() }.filter { it.isNotBlank() },
                        missingPoints = match.missingPoints.map { it.trim() }.filter { it.isNotBlank() },
                        incorrectStatements = match.incorrectStatements.map { it.trim() }.filter { it.isNotBlank() },
                        contradictions = match.contradictions.map { it.trim() }.filter { it.isNotBlank() },
                        irrelevantContent = match.irrelevantContent.map { it.trim() }.filter { it.isNotBlank() },
                        detailedExplanation = match.detailedExplanation.trim().ifBlank { match.deductionExplanation.trim() },
                        deductionExplanation = match.deductionExplanation.trim(),
                        modelAnswer = match.modelAnswer.trim().ifBlank { q.modelAnswer },
                        textbookReference = match.textbookReference.trim().ifBlank {
                            q.textbookReference.ifBlank { defaultTextbookForSubject(q.subjectName) }
                        },
                        improvementSuggestions = match.improvementSuggestions.map { it.trim() }.filter { it.isNotBlank() },
                        extractedHandwrittenText = match.extractedHandwrittenText.trim(),
                        unreadableFlags = match.unreadableFlags.map { it.trim() }.filter { it.isNotBlank() },
                        needsClearerImage = match.needsClearerImage,
                        uncertainJudgments = match.uncertainJudgments.map { it.trim() }.filter { it.isNotBlank() },
                        medicalTerminologyNote = match.medicalTerminologyNote.trim()
                    )
                }
            }

            val totalAwarded = roundHalf(evaluatedQuestions.sumOf { it.aiMarksAwarded }.coerceIn(0.0, totalMax))
            val anyUnreadable = dto.unreadableImageWarning || evaluatedQuestions.any { it.needsClearerImage || it.unreadableFlags.isNotEmpty() }

            AssessmentAiEvaluationReport(
                isProvisional = true,
                evaluationEngineNote = "PROVISIONAL AI EVALUATION — AI is an assistive evaluator and does not claim perfect accuracy. Final marks and publication require Administrator verification and approval.",
                evaluatedAtEpochMs = System.currentTimeMillis(),
                totalMaxMarks = totalMax,
                totalAiMarks = totalAwarded,
                overallSummary = dto.overallSummary.trim().ifBlank {
                    "Provisional rubric evaluation completed for ${questions.size} question(s). Total provisional score: $totalAwarded / $totalMax."
                },
                pageOrderVerified = dto.pageOrderVerified,
                extractedPagesCount = extractedPageCount,
                unreadableImageWarning = anyUnreadable,
                pendingOnlineAi = false,
                questionEvaluations = evaluatedQuestions
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Online AI theory evaluation unavailable; marking submission pending AI review", e)
            // Never fabricate fake AI marks when offline or service fails
            AssessmentAiEvaluationReport(
                isProvisional = true,
                evaluationEngineNote = "Online AI evaluation is currently pending (network/AI service unavailable). Administrator can trigger 'Run AI Evaluation' when online or evaluate manually.",
                evaluatedAtEpochMs = System.currentTimeMillis(),
                totalMaxMarks = totalMax,
                totalAiMarks = 0.0,
                overallSummary = "Submission securely recorded. Automatic AI evaluation could not complete right now (${e.localizedMessage ?: "offline"}). Re-run AI evaluation from the Administrator Review Console.",
                pageOrderVerified = true,
                extractedPagesCount = extractedPageCount,
                unreadableImageWarning = false,
                pendingOnlineAi = true,
                questionEvaluations = questions.map { q ->
                    QuestionAiEvaluation(
                        questionId = q.id,
                        questionText = q.questionText,
                        maxMarks = q.maxMarks.toDouble(),
                        aiMarksAwarded = 0.0,
                        rubricBreakdown = q.rubric.map { r ->
                            RubricComponentScore(r.title, r.maxMarks, 0.0, "Pending AI / Admin evaluation")
                        },
                        modelAnswer = q.modelAnswer,
                        textbookReference = q.textbookReference.ifBlank { defaultTextbookForSubject(q.subjectName) },
                        uncertainJudgments = listOf("Online AI evaluation did not execute; do not treat 0 as a graded score.")
                    )
                }
            )
        } finally {
            loadedImages.forEach { (_, bmp) -> if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    private fun buildStrictEvaluationPrompt(
        questions: List<AssessmentQuestion>,
        answerMap: Map<String, StudentQuestionAnswer>,
        subjectName: String,
        sheetLabels: List<String>
    ): String = buildString {
        appendLine("YOU ARE A STRICT INDIAN MBBS UNIVERSITY THEORY EXAMINER (NMC / CBME STANDARD).")
        appendLine("Evaluate each question individually using explicit rubric-based medical assessment — NEVER superficial keyword matching.")
        appendLine()
        appendLine("MANDATORY EVALUATION STANDARDS (ENFORCE ALL 12):")
        appendLine("1. Evaluate factual & conceptual accuracy rigorously against standard Indian MBBS textbooks and configured rubrics.")
        appendLine("2. AWARD MARKS FOR MEDICALLY CORRECT EQUIVALENT WORDING: Never penalize accurate synonyms, valid clinical phrasing, or equivalent explanations. Record accepted equivalent expressions in equivalentWordingAccepted.")
        appendLine("3. Do NOT award full marks for bare bulleted keywords or buzzwords without proper explanation/mechanism/context.")
        appendLine("4. Identify every correct point, every missing essential exam point (missingPoints), every factually incorrect statement (incorrectStatements), every self-contradiction or contradictory clinical statement (contradictions), and irrelevant content (irrelevantContent).")
        appendLine("5. Award marks transparently per rubric component (0.5 mark increments). Sum of rubric marks must align with aiMarksAwarded <= maxMarks.")
        appendLine("6. Provide both a clear detailedExplanation (why marks were awarded and where clinical reasoning succeeded or broke down) AND an explicit deductionExplanation detailing every mark deduction.")
        appendLine("7. Check medical terminology precision and note errors in medicalTerminologyNote.")
        appendLine("8. Provide a crisp, structured, exam-ready modelAnswer, textbookReference, and actionable improvementSuggestions for every question.")
        appendLine("9. Apply strict subject-specific MBBS standards:")
        appendLine("   - Anatomy / Physiology / Biochemistry: Gray's/BD Chaurasia, Guyton/GK Pal, Vasudevan/Harper — anatomical relations, physiological mechanisms, biochemical pathways & rate-limiting enzymes.")
        appendLine("   - Pathology / Pharmacology / Microbiology: Robbins/Harsh Mohan, KD Tripathi, Apurba Sastry — pathogenesis, microscopy/gross morphology, drug mechanisms/ADR/contraindications, lab diagnosis.")
        appendLine("   - PSM / Community Medicine: Park's Textbook of Preventive and Social Medicine, exact epidemiological definitions/formulas, levels of prevention, Indian National Health Programmes.")
        appendLine("   - FMT / Forensic Medicine & Toxicology: Reddy / Bardale, exact Indian legal provisions (BNS/IPC, BNSS/CrPC, BSA/IEA, POCSO, NDPS, MTP Act), medicolegal accuracy and autopsy/toxicology signs.")
        appendLine("   - Ophthalmology: Khurana, anatomical precision, slit-lamp/fundus clinical signs, differential diagnosis, medical & surgical management.")
        appendLine("   - ENT / Otorhinolaryngology: Dhingra, anatomical relations, audiometry/tuning-fork interpretation, staging, surgical & medical management.")
        appendLine("   - General Medicine / Surgery / OBG / Paediatrics: Harrison/Davidson, Bailey & Love/SRB, Dutta, Ghai — clinical staging, diagnostic criteria, first-line management, complications.")
        appendLine("10. HANDWRITTEN SHEET DISCIPLINE: Preserve page order strictly. Detect question boundaries/numbers across pages. Transcribe student's handwriting faithfully into extractedHandwrittenText using [UNREADABLE] for illegible words. NEVER guess or invent missing words. If handwriting/image is blurry, cropped, or illegible, add exact descriptions in unreadableFlags, set needsClearerImage=true, and flag in uncertainJudgments.")
        appendLine("11. If a student left a question blank in both typed and handwritten sheets, award 0.0 and state clearly that no answer was provided.")
        appendLine("12. Do NOT claim perfect accuracy. Whenever partial credit or handwriting ambiguity exists, document it honestly in uncertainJudgments for Administrator review.")
        appendLine()
        appendLine("ASSESSMENT SUBJECT: $subjectName")
        if (sheetLabels.isNotEmpty()) {
            appendLine("UPLOADED HANDWRITTEN SHEETS IN ORDER: ${sheetLabels.joinToString("; ")}")
        } else {
            appendLine("UPLOADED HANDWRITTEN SHEETS: None (evaluate typed answers below).")
        }
        appendLine()
        appendLine("QUESTIONS, RUBRICS & STUDENT TYPED ANSWERS:")
        questions.forEachIndexed { idx, q ->
            val ans = answerMap[q.id]
            appendLine("--- QUESTION ${idx + 1} [questionId: ${q.id}] ---")
            appendLine("Type: ${q.resolvedType.label} | Subject: ${q.subjectName} | Topic: ${q.topicTitle} | Max Marks: ${q.maxMarks}")
            appendLine("Question Text: ${q.questionText}")
            if (q.rubric.isNotEmpty()) {
                appendLine("Marking Rubric:")
                q.rubric.forEach { r ->
                    val pts = if (r.expectedPoints.isNotEmpty()) " -> Expected: ${r.expectedPoints.joinToString("; ")}" else ""
                    appendLine("  * ${r.title} (${r.maxMarks} marks)$pts")
                }
            }
            if (q.modelAnswer.isNotBlank()) {
                appendLine("Reference Key / Model Answer: ${q.modelAnswer.take(1500)}")
            }
            val typed = ans?.typedAnswer?.trim().orEmpty()
            appendLine("Student Typed Answer: ${if (typed.isBlank()) "[NONE — check uploaded handwritten sheets if any]" else typed.take(5000)}")
            if (!ans?.attachedPages.isNullOrEmpty()) {
                appendLine("Question-specific attached sheets: ${ans!!.attachedPages.joinToString(", ") { "#${it.pageOrder} ${it.fileName}" }}")
            }
            appendLine()
        }
        appendLine("Return JSON matching the exact schema with questionEvaluations containing an entry for EVERY questionId listed above.")
    }

    private suspend fun callAiJson(
        schema: Schema,
        input: Content,
        primaryThinking: ThinkingLevel
    ): String {
        return try {
            streamModelJson("gemini-4-hydrogen", primaryThinking, schema, input)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Primary model gemini-4-hydrogen failed; falling back to gemini-3.5-flash-lite", e)
            try {
                streamModelJson("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, schema, input)
            } catch (e2: CancellationException) {
                throw e2
            } catch (e2: Exception) {
                Log.w(TAG, "Secondary model gemini-3.5-flash-lite failed; falling back to gemini-3.1-flash-lite", e2)
                streamModelJson("gemini-3.1-flash-lite", ThinkingLevel.MINIMAL, schema, input)
            }
        }
    }

    private suspend fun streamModelJson(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        input: Content
    ): String {
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )
        return withTimeout(60_000L) {
            val sb = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString()
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            decodeScaledBitmapFromBytes(rawBytes)
        }.getOrNull()
    }

    private fun decodeScaledBitmapFromBytes(rawBytes: ByteArray): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (opts.outWidth / sample > 1400 || opts.outHeight / sample > 1400) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)?.also { bmp ->
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
        }.getOrNull()
    }

    private fun distributeMarks(count: Int, totalMarks: Int): List<Int> {
        if (count <= 1) return listOf(totalMarks.coerceAtLeast(1))
        val base = (totalMarks / count).coerceAtLeast(1)
        var remainder = (totalMarks - base * count).coerceAtLeast(0)
        return List(count) {
            if (remainder > 0) {
                remainder--
                base + 1
            } else {
                base
            }
        }
    }

    private fun normalizeRubric(
        raw: List<GeneratedRubricDto>,
        targetMarks: Int,
        topicTitle: String
    ): List<RubricCriterion> {
        if (raw.isEmpty()) return defaultRubricForMarks(targetMarks, topicTitle, emptyList())
        val cleaned = raw.mapIndexed { idx, r ->
            RubricCriterion(
                id = "r_${idx + 1}",
                title = r.title.trim().ifBlank { "Component ${idx + 1}" },
                maxMarks = roundHalf(r.maxMarks.coerceAtLeast(0.5)),
                expectedPoints = r.expectedPoints.map { it.trim() }.filter { it.isNotBlank() }
            )
        }
        val sum = cleaned.sumOf { it.maxMarks }
        if (sum == targetMarks.toDouble()) return cleaned
        val scale = targetMarks.toDouble() / sum.coerceAtLeast(0.5)
        var running = 0.0
        return cleaned.mapIndexed { idx, item ->
            val adjusted = if (idx == cleaned.lastIndex) {
                roundHalf((targetMarks.toDouble() - running).coerceAtLeast(0.5))
            } else {
                val v = roundHalf((item.maxMarks * scale).coerceAtLeast(0.5))
                running += v
                v
            }
            item.copy(maxMarks = adjusted)
        }
    }

    private fun defaultRubricForMarks(
        marks: Int,
        topicTitle: String,
        subtopics: List<String>
    ): List<RubricCriterion> {
        val m = marks.toDouble()
        val p1 = roundHalf((m * 0.25).coerceAtLeast(0.5))
        val p2 = roundHalf((m * 0.45).coerceAtLeast(1.0))
        val p3 = roundHalf((m - p1 - p2).coerceAtLeast(0.5))
        return listOf(
            RubricCriterion(
                id = "r_1",
                title = "Definition, Classification & Core Concept",
                maxMarks = p1,
                expectedPoints = listOf("Accurate MBBS definition of $topicTitle", "Standard textbook classification/terminology")
            ),
            RubricCriterion(
                id = "r_2",
                title = "Pathophysiology / Etiology / Key Clinical or Legal Points",
                maxMarks = p2,
                expectedPoints = if (subtopics.isNotEmpty()) subtopics.take(4) else listOf("Essential mechanism/features", "Diagnostic/medicolegal criteria")
            ),
            RubricCriterion(
                id = "r_3",
                title = "Management / Prevention / Applied Clinical Reasoning & Structure",
                maxMarks = p3,
                expectedPoints = listOf("Standard management or prevention protocol", "Clear headings and neat diagrams/flowcharts")
            )
        )
    }

    private fun buildFallbackStem(
        topic: DailyScheduleTopic,
        type: TheoryQuestionType,
        marks: Int
    ): String {
        val subHint = if (topic.subtopics.isNotEmpty()) {
            " Emphasize ${topic.subtopics.take(3).joinToString(", ")}."
        } else ""
        return when (type) {
            TheoryQuestionType.LONG_ANSWER ->
                "Discuss ${topic.topicTitle} (${topic.chapterTitle}) in detail covering etiology/classification, clinical features, diagnostic evaluation, and management.$subHint ($marks Marks)"
            TheoryQuestionType.CLINICAL_CASE ->
                "A patient presents to the teaching hospital OPD with classical features related to ${topic.topicTitle} (${topic.chapterTitle}). Outline the most likely diagnosis, differential diagnoses, key clinical/diagnostic findings, and step-wise management.$subHint ($marks Marks)"
            TheoryQuestionType.STRUCTURED ->
                "Write a structured MBBS answer on ${topic.topicTitle} under the headings: (a) Core Definition & Basis, (b) Key Clinical/Epidemiological or Medicolegal Aspects, (c) Management / Control Measures.$subHint ($marks Marks)"
            TheoryQuestionType.SHORT_ANSWER ->
                "Write a short note on ${topic.topicTitle} (${topic.chapterTitle}), highlighting high-yield MBBS examination points.$subHint ($marks Marks)"
        }
    }

    private fun buildFallbackModelAnswer(topic: DailyScheduleTopic, marks: Int): String {
        val ref = defaultTextbookForSubject(topic.subjectName)
        val subText = if (topic.subtopics.isNotEmpty()) {
            "\nKey Subtopics to Cover: ${topic.subtopics.joinToString("; ")}."
        } else ""
        return "Model Answer Framework ($marks Marks) — ${topic.subjectName} | ${topic.chapterTitle} — ${topic.topicTitle}:$subText\n" +
            "1. Definition & Classification using exact textbook terminology.\n" +
            "2. Etiopathogenesis / Epidemiology / Medicolegal basis as applicable.\n" +
            "3. Clinical presentation, diagnostic criteria, and investigations.\n" +
            "4. Step-wise management, prevention/national programme or legal provisions, and complications.\n" +
            "Reference: $ref."
    }

    fun defaultTextbookForSubject(subjectName: String): String {
        val lower = subjectName.lowercase()
        return when {
            "psm" in lower || "spm" in lower || "community" in lower ->
                "Park's Textbook of Preventive and Social Medicine (Latest Edition)"
            "fmt" in lower || "forensic" in lower ->
                "K.S. Narayan Reddy / Rajesh Bardale — Forensic Medicine & Toxicology (with BNS/BNSS/BSA & IPC provisions)"
            "ophth" in lower ->
                "A.K. Khurana — Comprehensive Ophthalmology"
            "ent" in lower || "otorhino" in lower ->
                "P.L. Dhingra & Shruti Dhingra — Diseases of Ear, Nose and Throat"
            else -> "Standard NMC-Recommended Indian MBBS Textbook"
        }
    }

    private fun roundHalf(value: Double): Double = (value * 2.0).roundToInt() / 2.0

    private companion object {
        const val TAG = "StrictTheoryAiEval"
    }
}
