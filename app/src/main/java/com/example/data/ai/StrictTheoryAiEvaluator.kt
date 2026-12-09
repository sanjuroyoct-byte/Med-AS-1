package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.academic.FirestoreSheetBlobStore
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
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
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

@Serializable
private data class FullMarksModelAnswerItemDto(
    val questionId: String = "",
    val modelAnswer: String = "",
    val textbookReference: String = ""
)

@Serializable
private data class FullMarksModelAnswerBatchDto(
    val answers: List<FullMarksModelAnswerItemDto> = emptyList()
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
                                ),
                                optionalProperties = listOf("justification")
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
                        "modelAnswer" to Schema.string(
                            description = "Complete, proper, full-marks Indian MBBS university exam answer for this exact question calibrated to maxMarks, structured with numbered headings and bold key medical terms (NEVER a generic framework or placeholder outline)."
                        ),
                        "textbookReference" to Schema.string(
                            description = "Exact Indian MBBS standard textbook name, edition/chapter or clinical guideline reference."
                        ),
                        "improvementSuggestions" to Schema.array(items = Schema.string()),
                        "extractedHandwrittenText" to Schema.string(),
                        "unreadableFlags" to Schema.array(items = Schema.string()),
                        "needsClearerImage" to Schema.boolean(),
                        "uncertainJudgments" to Schema.array(items = Schema.string()),
                        "medicalTerminologyNote" to Schema.string()
                    ),
                    optionalProperties = listOf(
                        "rubricBreakdown",
                        "correctPoints",
                        "equivalentWordingAccepted",
                        "missingPoints",
                        "incorrectStatements",
                        "contradictions",
                        "irrelevantContent",
                        "deductionExplanation",
                        "improvementSuggestions",
                        "extractedHandwrittenText",
                        "unreadableFlags",
                        "needsClearerImage",
                        "uncertainJudgments",
                        "medicalTerminologyNote"
                    )
                )
            )
        ),
        optionalProperties = listOf("pageOrderVerified", "unreadableImageWarning")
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
            appendLine("- Ground modelAnswer and textbookReference in standard Indian MBBS textbooks (Park for PSM/Community Medicine, Reddy/Bardale for FMT with Indian legal provisions BNS/BNSS/BSA/IPC, Khurana for Ophthalmology, Dhingra for ENT). Write the actual full-marks university answer with real medical facts, headings, and key points — never a placeholder outline.")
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
            val parsed = json.decodeFromString(GeneratedQuestionSetDto.serializer(), extractJsonObject(raw))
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
            val parsed = json.decodeFromString(GeneratedQuestionSetDto.serializer(), extractJsonObject(raw))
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
        subjectName: String,
        submissionId: String = ""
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

        val loadedJpegs = mutableListOf<Pair<String, ByteArray>>()
        val loadedPdfs = mutableListOf<Pair<String, ByteArray>>()
        var extractedPageCount = 0

        val appContext = context
        for (page in allPages.take(12)) {
            val isPdf = page.mimeType.equals("application/pdf", ignoreCase = true) ||
                page.fileName.endsWith(".pdf", ignoreCase = true)
            var loaded = false

            // Tier 1: Local device URI (same phone where student uploaded the sheet)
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
                                bitmapToCompressedJpeg(bmp)?.let { jpeg ->
                                    loadedJpegs.add("Sheet #${page.pageOrder} (${page.fileName} - PDF p.${idx + 1})" to jpeg)
                                    extractedPageCount++
                                }
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                            loaded = extractedPageCount > 0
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
                    decodeCompressedJpegFromUri(appContext, uri)?.let { jpeg ->
                        loadedJpegs.add("Sheet #${page.pageOrder} (${page.fileName})" to jpeg)
                        extractedPageCount++
                        loaded = true
                    }
                }
            }

            // Tier 2: Cross-device Firestore sheetBlobs subcollection (fast, works without Firebase Storage bucket)
            if (!loaded && appContext != null && submissionId.isNotBlank()) {
                val blob = FirestoreSheetBlobStore.fetchSheetBlobBytes(appContext, submissionId, page)
                if (blob != null) {
                    val (blobBytes, blobMime) = blob
                    if (blobMime.equals("application/pdf", ignoreCase = true)) {
                        var extractedFromTemp = false
                        val tmpFile = runCatching {
                            File.createTempFile("ai_eval_blob_", ".pdf", appContext.cacheDir).apply {
                                writeBytes(blobBytes)
                            }
                        }.getOrNull()
                        if (tmpFile != null) {
                            try {
                                val res = LargePdfPageExtractor.extractSelectedPages(appContext, Uri.fromFile(tmpFile), 1, 6)
                                val bmps = res.getOrDefault(emptyList())
                                if (bmps.isNotEmpty()) {
                                    bmps.forEachIndexed { idx, bmp ->
                                        bitmapToCompressedJpeg(bmp)?.let { jpeg ->
                                            loadedJpegs.add("Sheet #${page.pageOrder} (${page.fileName} - PDF p.${idx + 1})" to jpeg)
                                            extractedPageCount++
                                        }
                                        if (!bmp.isRecycled) bmp.recycle()
                                    }
                                    extractedFromTemp = true
                                    loaded = true
                                }
                            } finally {
                                runCatching { tmpFile.delete() }
                            }
                        }
                        if (!extractedFromTemp) {
                            loadedPdfs.add("Sheet #${page.pageOrder} (${page.fileName})" to blobBytes)
                            extractedPageCount++
                            loaded = true
                        }
                    } else {
                        val jpegBytes = decodeCompressedJpegFromBytes(blobBytes) ?: blobBytes
                        loadedJpegs.add("Sheet #${page.pageOrder} (${page.fileName})" to jpegBytes)
                        extractedPageCount++
                        loaded = true
                    }
                }
            }

            // Tier 3 & 4: Cross-device cloud fetch (HTTPS downloadUrl, then Firebase Storage storagePath)
            if (!loaded) {
                val remoteBytes = fetchRemoteSheetBytes(page)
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
                                            bitmapToCompressedJpeg(bmp)?.let { jpeg ->
                                                loadedJpegs.add("Sheet #${page.pageOrder} (${page.fileName} - PDF p.${idx + 1})" to jpeg)
                                                extractedPageCount++
                                            }
                                            if (!bmp.isRecycled) bmp.recycle()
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
                        decodeCompressedJpegFromBytes(remoteBytes)?.let { jpeg ->
                            loadedJpegs.add("Sheet #${page.pageOrder} (${page.fileName})" to jpeg)
                            extractedPageCount++
                        }
                    }
                }
            }
        }

        val hasAnyTypedAnswer = answers.any { it.typedAnswer.isNotBlank() }
        if (allPages.isNotEmpty() && loadedJpegs.isEmpty() && loadedPdfs.isEmpty() && !hasAnyTypedAnswer) {
            return@withContext AssessmentAiEvaluationReport(
                isProvisional = true,
                evaluationEngineNote = "Handwritten sheets (${allPages.size}) are not yet available in cloud storage for this device.",
                evaluatedAtEpochMs = System.currentTimeMillis(),
                totalMaxMarks = totalMax,
                totalAiMarks = 0.0,
                overallSummary = "Uploaded handwritten sheets (${allPages.size} file(s)) are not synced to cloud yet. On the student's phone, open the updated app and tap 'Re-Sync with Admin Portal', then tap 'Run AI Eval' again.",
                pageOrderVerified = true,
                extractedPagesCount = 0,
                unreadableImageWarning = false,
                pendingOnlineAi = true,
                questionEvaluations = questions.map { q ->
                    QuestionAiEvaluation(
                        questionId = q.id,
                        questionText = q.questionText,
                        maxMarks = q.maxMarks.toDouble(),
                        aiMarksAwarded = 0.0,
                        rubricBreakdown = q.rubric.map { r ->
                            RubricComponentScore(r.title, r.maxMarks, 0.0, "Awaiting cloud sheet upload")
                        },
                        modelAnswer = q.modelAnswer,
                        textbookReference = q.textbookReference.ifBlank { defaultTextbookForSubject(q.subjectName) },
                        uncertainJudgments = listOf("Uploaded handwritten sheet files were not reachable from cloud storage; do not treat 0 as a graded score.")
                    )
                }
            )
        }

        val prompt = buildStrictEvaluationPrompt(
            questions = questions,
            answerMap = answerMap,
            subjectName = subjectName,
            sheetLabels = loadedJpegs.map { it.first } + loadedPdfs.map { it.first }
        )

        val input = content(role = "user") {
            loadedJpegs.forEach { (label, jpegBytes) ->
                text("HANDWRITTEN ANSWER PAGE — $label:")
                inlineData(jpegBytes, "image/jpeg")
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
            val dto = json.decodeFromString(EvaluationReportDto.serializer(), extractJsonObject(rawJson))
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

                    val aiModelAns = match.modelAnswer.trim()
                    val resolvedModelAns = when {
                        aiModelAns.isNotBlank() && !isPlaceholderModelAnswer(aiModelAns) -> aiModelAns
                        q.modelAnswer.isNotBlank() && !isPlaceholderModelAnswer(q.modelAnswer) -> q.modelAnswer.trim()
                        else -> aiModelAns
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
                        modelAnswer = resolvedModelAns,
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

            // Guarantee every question has an actual full-marks university model answer (never a placeholder stub)
            val questionById = questions.associateBy { it.id }
            val needsFullModelAnswer = evaluatedQuestions.filter { qe ->
                val qMaxInt = qe.maxMarks.roundToInt()
                isPlaceholderModelAnswer(qe.modelAnswer) || (qMaxInt >= 5 && qe.modelAnswer.length < 180)
            }.mapNotNull { questionById[it.questionId] }

            val finalEvaluatedQuestions = if (needsFullModelAnswer.isNotEmpty()) {
                val backfilled = generateFullMarksModelAnswers(
                    questions = needsFullModelAnswer,
                    subjectName = subjectName
                )
                evaluatedQuestions.map { qe ->
                    val upgraded = backfilled[qe.questionId]
                    if (upgraded != null && upgraded.first.isNotBlank() && !isPlaceholderModelAnswer(upgraded.first)) {
                        qe.copy(
                            modelAnswer = upgraded.first,
                            textbookReference = upgraded.second.ifBlank { qe.textbookReference }
                        )
                    } else if (qe.modelAnswer.isBlank()) {
                        qe.copy(modelAnswer = questionById[qe.questionId]?.modelAnswer.orEmpty())
                    } else {
                        qe
                    }
                }
            } else {
                evaluatedQuestions
            }

            val totalAwarded = roundHalf(finalEvaluatedQuestions.sumOf { it.aiMarksAwarded }.coerceIn(0.0, totalMax))
            val anyUnreadable = dto.unreadableImageWarning || finalEvaluatedQuestions.any { it.needsClearerImage || it.unreadableFlags.isNotEmpty() }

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
                questionEvaluations = finalEvaluatedQuestions
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = formatAiFailureReason(e)
            Log.w(TAG, "Online AI theory evaluation failed: $reason", e)
            // Never fabricate fake AI marks when AI fails
            AssessmentAiEvaluationReport(
                isProvisional = true,
                evaluationEngineNote = "Online AI evaluation did not complete ($reason). Administrator can retry 'Run AI Eval' or evaluate manually.",
                evaluatedAtEpochMs = System.currentTimeMillis(),
                totalMaxMarks = totalMax,
                totalAiMarks = 0.0,
                overallSummary = "AI evaluation failed: $reason. Tap 'Run AI Eval' to retry or enter marks manually.",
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
                        uncertainJudgments = listOf("Online AI evaluation did not execute ($reason); do not treat 0 as a graded score.")
                    )
                }
            )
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
        appendLine("8. MANDATORY FULL-MARKS MODEL ANSWER (CRITICAL FOR STUDENT & ADMIN REVIEW): For EVERY question (even if the student left it blank or scored partially), write a COMPLETE, PROPER, DISTINCTION-LEVEL Indian MBBS university exam answer in modelAnswer that would earn FULL marks (${questions.joinToString("/") { "${it.maxMarks}M" }}):")
        appendLine("   - Answer EVERY subpart/heading asked in the exact order asked, using clear numbered headings (e.g., 1. Definition & Synonyms, 2. Etiology & Pathogenesis, 3. Clinical Features & Examination Signs, 4. Investigations / Diagnostic Criteria, 5. Step-wise Management [Medical, Surgical, Pediatric vs Adult as applicable], 6. Complications & Prognosis) with **bold** textbook terms, exact diagnostic thresholds/stages/dosages/classifications, and concise bullet points.")
        appendLine("   - Calibrate depth to maxMarks: for 10–15 Mark LAQs provide comprehensive full-marks depth across all subparts (at least 220–400 words of crisp, exam-ready structured content); for 5 Mark SAQs provide complete structured points (120–220 words); for 2–3 Mark VSAQs provide exact textbook definition and all scoring enumerations.")
        appendLine("   - STRICTLY FORBIDDEN: NEVER output generic templates, meta-instructions, or 'Model Answer Framework (...)' stubs. Write the ACTUAL authoritative medical answer ready for a student to study and reproduce for full marks, plus exact textbookReference and actionable improvementSuggestions.")
        appendLine("9. Apply strict subject-specific MBBS standards:")
        appendLine("   - Anatomy / Physiology / Biochemistry: Gray's/BD Chaurasia, Guyton/GK Pal, Vasudevan/Harper — anatomical relations, physiological mechanisms, biochemical pathways & rate-limiting enzymes.")
        appendLine("   - Pathology / Pharmacology / Microbiology: Robbins/Harsh Mohan, KD Tripathi, Apurba Sastry — pathogenesis, microscopy/gross morphology, drug mechanisms/ADR/contraindications, lab diagnosis.")
        appendLine("   - PSM / Community Medicine: Park's Textbook of Preventive and Social Medicine (28th Ed.), exact verbatim textbook epidemiological definitions (e.g., Epidemiology: \"The study of the occurrence and distribution of health-related events, states, and processes in specified populations, including the study of the determinants influencing such processes, and the application of this knowledge to control relevant health problems.\"), formulas, levels of prevention, and Indian National Health Programmes.")
        appendLine("   - FMT / Forensic Medicine & Toxicology: Reddy / Bardale, exact Indian legal provisions (BNS/IPC, BNSS/CrPC, BSA/IEA, POCSO, NDPS, MTP Act), medicolegal accuracy and autopsy/toxicology signs.")
        appendLine("   - Ophthalmology: Khurana, anatomical precision, slit-lamp/fundus clinical signs, differential diagnosis, medical & surgical management.")
        appendLine("   - ENT / Otorhinolaryngology: Dhingra, anatomical relations, audiometry/tuning-fork interpretation, staging, surgical & medical management.")
        appendLine("   - General Medicine / Surgery / OBG / Paediatrics: Harrison/Davidson, Bailey & Love/SRB, Dutta, Ghai — clinical staging, diagnostic criteria, first-line management, complications.")
        appendLine("10. HANDWRITTEN SHEET DISCIPLINE: Preserve page order strictly. Detect question boundaries/numbers across pages. Transcribe student's handwriting faithfully into extractedHandwrittenText using [UNREADABLE] for illegible words. NEVER guess or invent missing words. If handwriting/image is blurry, cropped, or illegible, add exact descriptions in unreadableFlags, set needsClearerImage=true, and flag in uncertainJudgments.")
        appendLine("11. If a student left a question blank in both typed and handwritten sheets, award 0.0 and state clearly that no answer was provided — STILL include the complete full-marks modelAnswer so the student can learn the correct answer.")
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
            if (q.modelAnswer.isNotBlank() && !isPlaceholderModelAnswer(q.modelAnswer)) {
                appendLine("Reference Key / Model Answer: ${q.modelAnswer.take(2000)}")
            }
            val typed = ans?.typedAnswer?.trim().orEmpty()
            appendLine("Student Typed Answer: ${if (typed.isBlank()) "[NONE — check uploaded handwritten sheets if any]" else typed.take(5000)}")
            if (!ans?.attachedPages.isNullOrEmpty()) {
                appendLine("Question-specific attached sheets: ${ans!!.attachedPages.joinToString(", ") { "#${it.pageOrder} ${it.fileName}" }}")
            }
            appendLine()
        }
        appendLine("Return ONLY valid JSON with keys: overallSummary, pageOrderVerified, unreadableImageWarning, questionEvaluations (array of objects with questionId, aiMarksAwarded, rubricBreakdown[{criterionTitle,maxMarks,awardedMarks,justification}], correctPoints, equivalentWordingAccepted, missingPoints, incorrectStatements, contradictions, irrelevantContent, detailedExplanation, deductionExplanation, modelAnswer, textbookReference, improvementSuggestions, extractedHandwrittenText, unreadableFlags, needsClearerImage, uncertainJudgments, medicalTerminologyNote) — one entry for EVERY questionId listed above. Ensure valid complete JSON with a thorough, proper full-marks textbook modelAnswer for EVERY question.")
    }

    private data class ModelAttempt(
        val modelName: String,
        val thinkingLevel: ThinkingLevel?,
        val useSchema: Boolean,
        val timeoutMs: Long
    )

    private suspend fun callAiJson(
        schema: Schema,
        input: Content,
        primaryThinking: ThinkingLevel
    ): String {
        ensureAppCheckReadyForAi(context, forceRefresh = false)
        val attempts = listOf(
            ModelAttempt("gemini-4-hydrogen", primaryThinking, useSchema = true, timeoutMs = 120_000L),
            ModelAttempt("gemini-3.1-flash-lite", ThinkingLevel.MINIMAL, useSchema = true, timeoutMs = 90_000L),
            ModelAttempt("gemini-2.5-flash", null, useSchema = true, timeoutMs = 90_000L),
            ModelAttempt("gemini-4-hydrogen", primaryThinking, useSchema = false, timeoutMs = 120_000L),
            ModelAttempt("gemini-2.5-flash", null, useSchema = false, timeoutMs = 90_000L)
        )
        val errors = mutableListOf<String>()
        var lastException: Exception? = null
        var appCheckRefreshed = false
        for (attempt in attempts) {
            try {
                val raw = streamModelJson(
                    modelName = attempt.modelName,
                    level = attempt.thinkingLevel,
                    schema = if (attempt.useSchema) schema else null,
                    input = input,
                    timeoutMs = attempt.timeoutMs
                )
                val cleaned = extractJsonObject(raw)
                if (cleaned.isNotBlank() && cleaned.startsWith("{") && cleaned.endsWith("}")) {
                    return cleaned
                }
                throw IllegalStateException("Empty or incomplete JSON returned by ${attempt.modelName}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val lowerMsg = e.localizedMessage.orEmpty().lowercase()
                if ("app check" in lowerMsg && !appCheckRefreshed) {
                    appCheckRefreshed = true
                    Log.w(TAG, "App Check rejected ${attempt.modelName}; forcing token refresh and retrying.")
                    ensureAppCheckReadyForAi(context, forceRefresh = true)
                    try {
                        val retryRaw = streamModelJson(
                            modelName = attempt.modelName,
                            level = attempt.thinkingLevel,
                            schema = if (attempt.useSchema) schema else null,
                            input = input,
                            timeoutMs = attempt.timeoutMs
                        )
                        val retryClean = extractJsonObject(retryRaw)
                        if (retryClean.isNotBlank() && retryClean.startsWith("{") && retryClean.endsWith("}")) {
                            return retryClean
                        }
                    } catch (retryErr: CancellationException) {
                        throw retryErr
                    } catch (retryErr: Exception) {
                        throw IllegalStateException(
                            enrichAppCheckErrorMessage(retryErr.localizedMessage ?: e.localizedMessage),
                            retryErr
                        )
                    }
                }
                lastException = e
                val msg = enrichAppCheckErrorMessage(e.localizedMessage)?.replace("\n", " ")?.take(180)
                    ?: e::class.simpleName.orEmpty()
                errors.add("${attempt.modelName}${if (!attempt.useSchema) "(plain)" else ""}: $msg")
                Log.w(TAG, "AI attempt failed (${attempt.modelName}, schema=${attempt.useSchema}): $msg", e)
                if ("app check" in lowerMsg) break
            }
        }
        throw IllegalStateException(
            errors.firstOrNull() ?: lastException?.localizedMessage ?: "All Gemini AI evaluation attempts failed",
            lastException
        )
    }

    private suspend fun streamModelJson(
        modelName: String,
        level: ThinkingLevel?,
        schema: Schema?,
        input: Content,
        timeoutMs: Long
    ): String {
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                if (schema != null) {
                    responseSchema = schema
                }
                if (level != null) {
                    thinkingConfig = thinkingConfig { thinkingLevel = level }
                }
            }
        )
        return withTimeout(timeoutMs) {
            val sb = StringBuilder()
            try {
                model.generateContentStream(input).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
            } catch (streamErr: CancellationException) {
                throw streamErr
            } catch (streamErr: Exception) {
                if (sb.isNotEmpty()) return@withTimeout sb.toString()
                // Fallback to unary generateContent if streaming transport fails on mobile carrier
                val unary = model.generateContent(input)
                return@withTimeout unary.text.orEmpty()
            }
            val result = sb.toString().trim()
            if (result.isNotBlank()) result else model.generateContent(input).text.orEmpty()
        }
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) {
            trimmed.substring(start, end + 1)
        } else {
            trimmed
        }
    }

    private fun formatAiFailureReason(e: Exception): String {
        val raw = e.localizedMessage?.replace("\n", " ")?.trim().orEmpty()
        val lower = raw.lowercase()
        return when {
            "app check" in lower || "attestation" in lower ->
                "Firebase App Check rejected request (${enrichAppCheckErrorMessage(raw).take(200)})"
            "unknownhost" in lower || "unable to resolve host" in lower || "network is unreachable" in lower ->
                "No internet connection"
            "timed out" in lower || "timeout" in lower ->
                "AI request timed out while analyzing sheets"
            "quota" in lower || "429" in lower || "resource_exhausted" in lower ->
                "AI quota busy — please retry in 30 seconds"
            "403" in lower || "permission_denied" in lower || "api has not been used" in lower ->
                "Firebase AI API access denied (${raw.take(140)})"
            "404" in lower || "not found" in lower ->
                "AI model unavailable (${raw.take(120)})"
            raw.isNotBlank() -> raw.take(160)
            else -> e::class.simpleName ?: "Unknown AI error"
        }
    }

    private suspend fun fetchRemoteSheetBytes(page: UploadedSheetPage): ByteArray? {
        if (page.downloadUrl.startsWith("https://")) {
            val viaUrl = runCatching {
                val conn = (URL(page.downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    instanceFollowRedirects = true
                }
                try {
                    conn.inputStream.use { it.readBytes() }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (viaUrl != null && viaUrl.isNotEmpty()) return viaUrl
        }
        if (page.storagePath.isNotBlank()) {
            val viaStorage = runCatching {
                FirebaseStorage.getInstance().reference
                    .child(page.storagePath)
                    .getBytes(12L * 1024L * 1024L)
                    .await()
            }.getOrNull()
            if (viaStorage != null && viaStorage.isNotEmpty()) return viaStorage
        }
        return null
    }

    private fun decodeCompressedJpegFromUri(context: Context, uri: Uri): ByteArray? {
        return runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            decodeCompressedJpegFromBytes(rawBytes)
        }.getOrNull()
    }

    private fun decodeCompressedJpegFromBytes(rawBytes: ByteArray): ByteArray? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 1280) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
            try {
                bitmapToCompressedJpeg(bmp)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }.getOrNull()
    }

    private fun bitmapToCompressedJpeg(bmp: Bitmap): ByteArray? {
        return runCatching {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray().takeIf { it.isNotEmpty() }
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
                "Park's Textbook of Preventive and Social Medicine (28th Edition)"
            "fmt" in lower || "forensic" in lower ->
                "K.S. Narayan Reddy / Rajesh Bardale — Forensic Medicine & Toxicology (with BNS/BNSS/BSA & IPC provisions)"
            "ophth" in lower ->
                "A.K. Khurana — Comprehensive Ophthalmology"
            "ent" in lower || "otorhino" in lower ->
                "P.L. Dhingra & Shruti Dhingra — Diseases of Ear, Nose and Throat"
            else -> "Standard NMC-Recommended Indian MBBS Textbook"
        }
    }

    private val fullMarksModelAnswerSchema = Schema.obj(
        properties = mapOf(
            "answers" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "questionId" to Schema.string(),
                        "modelAnswer" to Schema.string(
                            description = "Complete, proper, full-marks Indian MBBS university exam answer for this exact question calibrated to maxMarks, with numbered headings and bold medical terminology."
                        ),
                        "textbookReference" to Schema.string()
                    )
                )
            )
        )
    )

    internal fun isPlaceholderModelAnswer(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return true
        val lower = trimmed.lowercase()
        return lower.startsWith("model answer framework") ||
            lower.contains("definition & classification using exact textbook terminology") ||
            lower.contains("etiopathogenesis / epidemiology / medicolegal basis as applicable")
    }

    private suspend fun generateFullMarksModelAnswers(
        questions: List<AssessmentQuestion>,
        subjectName: String
    ): Map<String, Pair<String, String>> {
        if (questions.isEmpty()) return emptyMap()
        val prompt = buildString {
            appendLine("YOU ARE A SENIOR INDIAN MBBS UNIVERSITY EXAMINER (NMC / CBME STANDARD).")
            appendLine("Write the COMPLETE, PROPER, DISTINCTION-LEVEL FULL-MARKS UNIVERSITY MODEL ANSWER for each question below so a student can read it and learn exactly what to write to score FULL marks.")
            appendLine("Subject: $subjectName")
            appendLine("STRICT RULES:")
            appendLine("1. Answer EVERY subpart and heading asked in the exact order asked.")
            appendLine("2. Use clean numbered section headings (e.g., 1. Definition & Synonyms, 2. Etiology & Pathogenesis, 3. Clinical Features & Examination Signs, 4. Investigations & Diagnostic Criteria, 5. Step-wise Management [Medical, Surgical, Pediatric vs Adult as applicable], 6. Complications & Prognosis) with **bold** key textbook terms and high-yield bullet points.")
            appendLine("3. Calibrate depth to maxMarks: 10–15 Marks LAQ = comprehensive full-marks answer (250–450 words); 5 Marks SAQ = complete structured answer (130–220 words); 2–3 Marks VSAQ = exact definition + all scoring points.")
            appendLine("4. NEVER output meta-outlines, generic templates, or 'Model Answer Framework (...)' placeholders. Write real, accurate, textbook-grounded Indian MBBS medical content.")
            appendLine()
            questions.forEachIndexed { index, q ->
                appendLine("QUESTION ${index + 1} [questionId: ${q.id}] | Max Marks: ${q.maxMarks} | Subject: ${q.subjectName} | Topic: ${q.topicTitle}")
                appendLine("Question Text: ${q.questionText}")
                if (q.rubric.isNotEmpty()) {
                    appendLine("Rubric Expectations: ${q.rubric.joinToString("; ") { "${it.title} (${it.maxMarks}M)" }}")
                }
                appendLine()
            }
            appendLine("Return ONLY valid JSON with key 'answers' (array of {questionId, modelAnswer, textbookReference}), one entry for every questionId above.")
        }

        return runCatching {
            val raw = callAiJson(
                schema = fullMarksModelAnswerSchema,
                input = content(role = "user") { text(prompt) },
                primaryThinking = ThinkingLevel.LOW
            )
            val parsed = json.decodeFromString(
                FullMarksModelAnswerBatchDto.serializer(),
                extractJsonObject(raw)
            )
            parsed.answers.associate { item ->
                item.questionId to (item.modelAnswer.trim() to item.textbookReference.trim())
            }
        }.onFailure { err ->
            Log.w(TAG, "Full-marks model answer backfill failed: ${err.localizedMessage}", err)
        }.getOrDefault(emptyMap())
    }

    private fun roundHalf(value: Double): Double = (value * 2.0).roundToInt() / 2.0

    private companion object {
        const val TAG = "StrictTheoryAiEval"
    }
}
