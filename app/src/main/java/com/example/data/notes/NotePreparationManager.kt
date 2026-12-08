package com.example.data.notes

import android.graphics.Bitmap
import com.example.data.ai.GeneratedSmartNotePayload
import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.local.MedAsDao
import com.example.data.local.NotePrepQueueEntity
import com.example.data.local.SmartExamNoteEntity
import com.example.domain.model.AnswerStatus
import com.example.domain.model.BackgroundPrepProgress
import com.example.domain.model.ComparisonTable
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.PrepQueueStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.SmartExamNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

interface NoteAiBackend {
    suspend fun generateNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): Result<GeneratedSmartNotePayload>

    suspend fun generateNoteWithCorrection(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        correctionFeedback: String
    ): Result<GeneratedSmartNotePayload> = generateNote(
        question = question,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        marksOption = marksOption
    )

    suspend fun generateNoteFromPdf(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pdfBytes: ByteArray
    ): Result<GeneratedSmartNotePayload> =
        Result.failure(UnsupportedOperationException("PDF study note import is not enabled on this backend."))

    suspend fun generateNoteFromPdfPages(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pageBitmaps: List<Bitmap>,
        pageRangeLabel: String
    ): Result<GeneratedSmartNotePayload> =
        Result.failure(UnsupportedOperationException("Large PDF page synthesis is not enabled on this backend."))

    suspend fun generateDiagramImage(
        diagramSpec: MedicalDiagramSpec,
        questionText: String,
        subjectName: String
    ): Result<String>
}

class FirebaseNoteAiBackend(
    private val generator: SmartExamNoteGenerator
) : NoteAiBackend {
    override suspend fun generateNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): Result<GeneratedSmartNotePayload> = generator.generateSmartExamNote(
        question = question,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        marksOption = marksOption
    )

    override suspend fun generateNoteWithCorrection(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        correctionFeedback: String
    ): Result<GeneratedSmartNotePayload> = generator.generateSmartExamNote(
        question = question,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        marksOption = marksOption,
        correctionFeedback = correctionFeedback
    )

    override suspend fun generateNoteFromPdf(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pdfBytes: ByteArray
    ): Result<GeneratedSmartNotePayload> = generator.generateSmartExamNoteFromPdf(
        question = question,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        marksOption = marksOption,
        pdfBytes = pdfBytes
    )

    override suspend fun generateNoteFromPdfPages(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pageBitmaps: List<Bitmap>,
        pageRangeLabel: String
    ): Result<GeneratedSmartNotePayload> = generator.generateSmartExamNoteFromPdfPages(
        question = question,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        marksOption = marksOption,
        pageBitmaps = pageBitmaps,
        pageRangeLabel = pageRangeLabel
    )

    override suspend fun generateDiagramImage(
        diagramSpec: MedicalDiagramSpec,
        questionText: String,
        subjectName: String
    ): Result<String> = generator.generateDiagramIllustration(
        diagramSpec = diagramSpec,
        questionText = questionText,
        subjectName = subjectName
    )
}

@Serializable
data class VerifiedNoteSnapshot(
    val level1Understand: String,
    val level2Learn: String,
    val sectionsJson: String,
    val comparisonTablesJson: String,
    val flowchartJson: String?,
    val diagramsJson: String,
    val vivaPearlsJson: String,
    val diagramRefsJson: String,
    val contentVersion: Int,
    val generatedAtEpochMs: Long,
    val isVerified: Boolean
)

class NotePreparationManager(
    private val dao: MedAsDao,
    private val aiBackend: NoteAiBackend,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scopeExceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("NotePrepManager", "Uncaught background preparation error", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher + scopeExceptionHandler)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val inFlightMutex = Mutex()
    private val inFlightKeys = mutableSetOf<String>()
    private val batchMutex = Mutex()

    private val _progress = MutableStateFlow(BackgroundPrepProgress())
    val progress: StateFlow<BackgroundPrepProgress> = _progress.asStateFlow()

    fun keyFor(questionId: String, marks: Int): String = "${questionId}_$marks"

    /**
     * Checks local cache when a question opens.
     * - If READY_COMPLETE: does NOTHING (zero unnecessary AI calls).
     * - If NOT_GENERATED: does NOTHING (honest missing state + optional user trigger).
     * - If BASIC_PREPARED: launches non-blocking background AI completion cleanly without duplicates.
     */
    fun requestBackgroundCompletionIfNeeded(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ) {
        scope.launch {
            try {
                val existing = withContext(ioDispatcher) {
                    dao.getSmartNoteSync(question.id, marksOption.marks)
                } ?: return@launch

                if (existing.generationStatus != NoteGenerationStatus.BASIC_PREPARED.name) {
                    return@launch
                }

                generateOrUpdateNote(
                    question = question,
                    subjectName = subjectName,
                    chapterTitle = chapterTitle,
                    marksOption = marksOption,
                    isExplicitUpdate = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.e("NotePrepManager", "Background completion failed safely", t)
            }
        }
    }

    suspend fun generateOrUpdateNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        isExplicitUpdate: Boolean
    ): Result<SmartExamNote> {
        return executeNoteGeneration(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption,
            isExplicitUpdate = isExplicitUpdate,
            correctiveRetryCall = { feedback ->
                aiBackend.generateNoteWithCorrection(
                    question = question,
                    subjectName = subjectName,
                    chapterTitle = chapterTitle,
                    marksOption = marksOption,
                    correctionFeedback = feedback
                )
            }
        ) {
            aiBackend.generateNote(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption
            )
        }
    }

    suspend fun generateOrUpdateNoteFromPdf(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pdfBytes: ByteArray
    ): Result<SmartExamNote> {
        if (pdfBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selected PDF file is empty."))
        }
        if (pdfBytes.size > SmartExamNoteGenerator.MAX_PDF_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "PDF exceeds the 15 MB direct upload limit. Please select a topic page range instead."
                )
            )
        }
        return executeNoteGeneration(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption,
            isExplicitUpdate = true
        ) {
            aiBackend.generateNoteFromPdf(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption,
                pdfBytes = pdfBytes
            )
        }
    }

    suspend fun generateOrUpdateNoteFromPdfPages(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        pageBitmaps: List<Bitmap>,
        pageRangeLabel: String
    ): Result<SmartExamNote> {
        if (pageBitmaps.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please select at least 1 PDF page."))
        }
        return executeNoteGeneration(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption,
            isExplicitUpdate = true
        ) {
            aiBackend.generateNoteFromPdfPages(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption,
                pageBitmaps = pageBitmaps,
                pageRangeLabel = pageRangeLabel
            )
        }
    }

    private suspend fun executeNoteGeneration(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        isExplicitUpdate: Boolean,
        correctiveRetryCall: (suspend (String) -> Result<GeneratedSmartNotePayload>)? = null,
        generatorCall: suspend () -> Result<GeneratedSmartNotePayload>
    ): Result<SmartExamNote> {
        val key = keyFor(question.id, marksOption.marks)
        val acquired = inFlightMutex.withLock {
            if (key in inFlightKeys) {
                false
            } else {
                inFlightKeys.add(key)
                _progress.update { it.copy(activeNoteKeys = inFlightKeys.toSet()) }
                true
            }
        }
        if (!acquired) {
            val existing = withContext(ioDispatcher) { dao.getSmartNoteSync(question.id, marksOption.marks) }
            return if (existing != null) {
                Result.success(existing.toDomain(json))
            } else {
                Result.failure(IllegalStateException("Note generation is already running in the background."))
            }
        }

        try {
            val spec = QuestionContentValidator.parseQuestion(question)
            val existing = withContext(ioDispatcher) {
                dao.getSmartNoteSync(question.id, marksOption.marks)
            }

            // Do not auto-regenerate complete verified notes unless explicitly requested,
            // PROVIDED the existing cached note still passes question-identity & relevance validation!
            if (!isExplicitUpdate &&
                existing != null &&
                existing.generationStatus == NoteGenerationStatus.READY_COMPLETE.name &&
                existing.isVerified &&
                QuestionContentValidator.validateNoteAgainstQuestion(question, existing.toDomain(json)).isValid
            ) {
                return Result.success(existing.toDomain(json))
            }

            // Preserve previous verified snapshot before replacing content
            val previousBackupJson = when {
                existing == null -> null
                existing.isVerified &&
                    existing.generationStatus == NoteGenerationStatus.READY_COMPLETE.name &&
                    QuestionContentValidator.validateNoteAgainstQuestion(question, existing.toDomain(json)).isValid -> {
                    encodeSnapshot(existing)
                }
                else -> existing.verifiedBackupJson
            }

            val generatedResult = generatorCall()

            var generated = generatedResult.getOrElse { err ->
                if (err is CancellationException) throw err
                val errMsg = err.message ?: "Unable to complete note generation."
                withContext(ioDispatcher) {
                    if (existing != null) {
                        // Preserve existing verified or basic content untouched; record error only
                        dao.upsertSmartNote(existing.copy(lastError = errMsg))
                    }
                    dao.getQueueItemSync(question.id, marksOption.marks)?.let { qItem ->
                        dao.updateQueueItemStatus(
                            id = qItem.id,
                            status = PrepQueueStatus.FAILED.name,
                            attemptCount = qItem.attemptCount + 1,
                            lastError = errMsg,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                }
                return Result.failure(err)
            }

            // Pre-save relevance & subpart validation (NEVER silently save unrelated or unidentifiable content!)
            var validation = QuestionContentValidator.validatePayloadAgainstQuestion(question, generated)
            if (validation.status == com.example.domain.model.NoteRelevanceStatus.UNIDENTIFIED_QUESTION) {
                val issueMsg = "AI could not confidently identify this question: ${validation.diagnosticSummary}"
                withContext(ioDispatcher) {
                    if (existing != null) {
                        dao.upsertSmartNote(
                            existing.copy(
                                lastError = issueMsg,
                                validationNote = issueMsg
                            )
                        )
                    }
                }
                return Result.failure(IllegalStateException(issueMsg))
            }

            if (!validation.isValid && correctiveRetryCall != null) {
                val retryRes = correctiveRetryCall(validation.diagnosticSummary)
                val retryPayload = retryRes.getOrNull()
                if (retryPayload != null) {
                    val retryValidation = QuestionContentValidator.validatePayloadAgainstQuestion(question, retryPayload)
                    if (retryValidation.isValid) {
                        generated = retryPayload
                        validation = retryValidation
                    } else {
                        validation = retryValidation
                    }
                }
            }

            if (!validation.isValid) {
                val mismatchErr = IllegalStateException(
                    "Relevance validation flagged this response for manual review (not saved): ${validation.diagnosticSummary}"
                )
                withContext(ioDispatcher) {
                    if (existing != null) {
                        dao.upsertSmartNote(
                            existing.copy(
                                lastError = mismatchErr.message,
                                validationNote = validation.diagnosticSummary
                            )
                        )
                    }
                    dao.getQueueItemSync(question.id, marksOption.marks)?.let { qItem ->
                        dao.updateQueueItemStatus(
                            id = qItem.id,
                            status = PrepQueueStatus.FAILED.name,
                            attemptCount = qItem.attemptCount + 1,
                            lastError = mismatchErr.message,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                }
                return Result.failure(mismatchErr)
            }

            if (generated.examSections.isEmpty() || generated.level1Understand.isBlank()) {
                val emptyErr = IllegalStateException("Generated response was incomplete; existing cached content preserved.")
                withContext(ioDispatcher) {
                    if (existing != null) {
                        dao.upsertSmartNote(existing.copy(lastError = emptyErr.message))
                    }
                }
                return Result.failure(emptyErr)
            }

            val now = System.currentTimeMillis()
            val noteId = "${question.id}_${marksOption.marks}"
            val existingImagePaths = existing?.let { old ->
                runCatching {
                    json.decodeFromString(ListSerializer(MedicalDiagramSpec.serializer()), old.diagramsJson)
                }.getOrDefault(emptyList()).associate { it.title to it.localImagePath }
            }.orEmpty()

            val diagramSpecs = generated.diagrams.mapIndexed { idx, dto ->
                MedicalDiagramSpec(
                    id = "${noteId}_diag_${idx + 1}",
                    title = dto.title,
                    category = dto.category,
                    caption = dto.caption,
                    diagramType = dto.diagramType,
                    nodes = dto.nodes,
                    edges = dto.edges,
                    legendItems = dto.legendItems,
                    localImagePath = existingImagePaths[dto.title]
                )
            }
            val nextVersion = if (existing != null && existing.generationStatus == NoteGenerationStatus.READY_COMPLETE.name) {
                existing.contentVersion + 1
            } else {
                existing?.contentVersion ?: 1
            }

            val entity = SmartExamNoteEntity(
                id = noteId,
                questionId = question.id,
                marks = marksOption.marks,
                level1Understand = generated.level1Understand,
                level2Learn = generated.level2Learn,
                sectionsJson = json.encodeToString(ListSerializer(ExamNoteSection.serializer()), generated.examSections),
                comparisonTablesJson = json.encodeToString(ListSerializer(ComparisonTable.serializer()), generated.comparisonTables),
                flowchartJson = generated.flowchart?.let { json.encodeToString(FlowchartBlock.serializer(), it) },
                diagramsJson = json.encodeToString(ListSerializer(MedicalDiagramSpec.serializer()), diagramSpecs),
                vivaPearlsJson = json.encodeToString(ListSerializer(String.serializer()), generated.vivaPearls),
                isVerified = true,
                generatedAtEpochMs = now,
                originalQuestion = question.originalText,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                diagramRefsJson = json.encodeToString(ListSerializer(String.serializer()), diagramSpecs.map { it.id }),
                contentVersion = nextVersion,
                generationStatus = NoteGenerationStatus.READY_COMPLETE.name,
                lastError = null,
                verifiedBackupJson = previousBackupJson,
                subjectId = question.subjectId,
                syllabusVersion = spec.syllabusVersion,
                questionFingerprint = spec.questionFingerprint,
                relevanceStatus = com.example.domain.model.NoteRelevanceStatus.VERIFIED.name,
                validationNote = validation.diagnosticSummary
            )

            withContext(ioDispatcher) {
                dao.upsertSmartNote(entity)
                dao.updateQuestionAnswerStatus(question.id, AnswerStatus.COMPLETED.name)
                dao.markQueueCompletedIfExists(question.id, marksOption.marks, now)
            }
            return Result.success(entity.toDomain(json))
        } finally {
            inFlightMutex.withLock {
                inFlightKeys.remove(key)
                _progress.update { it.copy(activeNoteKeys = inFlightKeys.toSet()) }
            }
        }
    }

    suspend fun restorePreviousVerifiedNote(questionId: String, marks: Int): Result<SmartExamNote> {
        return withContext(ioDispatcher) {
            val current = dao.getSmartNoteSync(questionId, marks)
                ?: return@withContext Result.failure(IllegalStateException("No cached note found."))
            val backupJson = current.verifiedBackupJson
                ?: return@withContext Result.failure(IllegalStateException("No previous verified snapshot available."))

            val snapshot = runCatching {
                json.decodeFromString(VerifiedNoteSnapshot.serializer(), backupJson)
            }.getOrElse {
                return@withContext Result.failure(IllegalStateException("Saved backup snapshot is unreadable."))
            }

            val restored = current.copy(
                level1Understand = snapshot.level1Understand,
                level2Learn = snapshot.level2Learn,
                sectionsJson = snapshot.sectionsJson,
                comparisonTablesJson = snapshot.comparisonTablesJson,
                flowchartJson = snapshot.flowchartJson,
                diagramsJson = snapshot.diagramsJson,
                vivaPearlsJson = snapshot.vivaPearlsJson,
                diagramRefsJson = snapshot.diagramRefsJson,
                contentVersion = snapshot.contentVersion,
                generatedAtEpochMs = snapshot.generatedAtEpochMs,
                isVerified = snapshot.isVerified,
                generationStatus = NoteGenerationStatus.READY_COMPLETE.name,
                lastError = null,
                verifiedBackupJson = null
            )
            dao.upsertSmartNote(restored)
            Result.success(restored.toDomain(json))
        }
    }

    suspend fun enqueueQuestion(question: QuestionItem, marks: Int) {
        withContext(ioDispatcher) {
            val now = System.currentTimeMillis()
            val qEntity = dao.getQuestionByIdSync(question.id) ?: return@withContext
            val (tier, score) = NotePreparationPriority.classify(qEntity)
            val existing = dao.getQueueItemSync(question.id, marks)
            val existingNote = dao.getSmartNoteSync(question.id, marks)
            if (existingNote?.generationStatus == NoteGenerationStatus.READY_COMPLETE.name) {
                dao.upsertQueueItem(
                    NotePrepQueueEntity(
                        id = existing?.id ?: "queue_${question.id}_$marks",
                        questionId = question.id,
                        marks = marks,
                        priorityTier = tier.rank,
                        priorityScore = score,
                        status = PrepQueueStatus.COMPLETED.name,
                        attemptCount = existing?.attemptCount ?: 0,
                        lastError = null,
                        updatedAtEpochMs = now
                    )
                )
                return@withContext
            }

            dao.upsertQueueItem(
                NotePrepQueueEntity(
                    id = existing?.id ?: "queue_${question.id}_$marks",
                    questionId = question.id,
                    marks = marks,
                    priorityTier = tier.rank,
                    priorityScore = score,
                    status = PrepQueueStatus.QUEUED.name,
                    attemptCount = existing?.attemptCount ?: 0,
                    lastError = null,
                    updatedAtEpochMs = now
                )
            )
        }
    }

    suspend fun updateAsramTagAndQueuePriority(questionId: String, isAsramFirstInternal: Boolean) {
        withContext(ioDispatcher) {
            dao.updateQuestionAsramTag(questionId, isAsramFirstInternal)
            val updated = dao.getQuestionByIdSync(questionId) ?: return@withContext
            val (tier, score) = NotePreparationPriority.classify(updated)
            dao.updateQueuePriorityForQuestion(
                questionId = questionId,
                priorityTier = tier.rank,
                priorityScore = score,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun retryFailedQueueItems() {
        withContext(ioDispatcher) {
            dao.resetFailedQueueItems(System.currentTimeMillis())
        }
    }

    suspend fun runNextBatch(batchSize: Int = 3): Result<Int> {
        if (!batchMutex.tryLock()) {
            return Result.failure(IllegalStateException("A background preparation batch is already running."))
        }
        try {
            val now = System.currentTimeMillis()
            val batch = withContext(ioDispatcher) {
                dao.resetStuckInProgressQueueItems(now)
                dao.getNextQueuedBatch(batchSize)
            }
            if (batch.isEmpty()) {
                _progress.update {
                    it.copy(
                        isBatchRunning = false,
                        currentBatchLabel = null,
                        lastBatchMessage = "No queued notes pending in the preparation queue.",
                        lastBatchIsError = false
                    )
                }
                return Result.success(0)
            }

            var completedCount = 0
            var failedCount = 0

            _progress.update {
                it.copy(
                    isBatchRunning = true,
                    currentBatchLabel = "Preparing 0/${batch.size} high-priority exam notes...",
                    lastBatchMessage = null,
                    lastBatchIsError = false
                )
            }

            batch.forEachIndexed { idx, item ->
                val qEntity = withContext(ioDispatcher) { dao.getQuestionByIdSync(item.questionId) }
                if (qEntity == null) {
                    withContext(ioDispatcher) {
                        dao.updateQueueItemStatus(
                            id = item.id,
                            status = PrepQueueStatus.FAILED.name,
                            attemptCount = item.attemptCount + 1,
                            lastError = "Question record missing.",
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                    failedCount += 1
                    return@forEachIndexed
                }

                // Deduplicate: if already READY_COMPLETE, mark queue item COMPLETED without calling AI
                val existingNote = withContext(ioDispatcher) {
                    dao.getSmartNoteSync(item.questionId, item.marks)
                }
                if (existingNote?.generationStatus == NoteGenerationStatus.READY_COMPLETE.name) {
                    withContext(ioDispatcher) {
                        dao.updateQueueItemStatus(
                            id = item.id,
                            status = PrepQueueStatus.COMPLETED.name,
                            attemptCount = item.attemptCount,
                            lastError = null,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                    completedCount += 1
                    return@forEachIndexed
                }

                val subjectName = withContext(ioDispatcher) {
                    dao.getSubjectByIdSync(qEntity.subjectId)?.name ?: "MBBS"
                }
                val chapterTitle = withContext(ioDispatcher) {
                    dao.getChapterByIdSync(qEntity.chapterId)?.title ?: "Syllabus"
                }

                _progress.update {
                    it.copy(
                        isBatchRunning = true,
                        currentBatchLabel = "Preparing ${idx + 1}/${batch.size}: ${qEntity.originalText.take(42)}..."
                    )
                }

                withContext(ioDispatcher) {
                    dao.updateQueueItemStatus(
                        id = item.id,
                        status = PrepQueueStatus.IN_PROGRESS.name,
                        attemptCount = item.attemptCount + 1,
                        lastError = null,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                }

                val domainQ = QuestionItem(
                    id = qEntity.id,
                    subjectId = qEntity.subjectId,
                    chapterId = qEntity.chapterId,
                    topicId = qEntity.topicId,
                    importBatchId = qEntity.importBatchId,
                    sourceType = runCatching { QuestionSourceType.valueOf(qEntity.sourceType) }
                        .getOrDefault(QuestionSourceType.TM_ORIGINAL),
                    originalText = qEntity.originalText,
                    questionType = runCatching { QuestionFormatType.valueOf(qEntity.questionType) }
                        .getOrDefault(QuestionFormatType.SAQ_VSAQ),
                    starCount = qEntity.starCount,
                    originalStarMark = qEntity.originalStarMark,
                    importanceLabel = qEntity.importanceLabel,
                    marksHint = qEntity.marksHint,
                    remarks = qEntity.remarks,
                    categoryTags = qEntity.categoryTags.split('|').filter { it.isNotBlank() },
                    sourcePage = qEntity.sourcePage,
                    orderIndex = qEntity.orderIndex,
                    answerStatus = runCatching { AnswerStatus.valueOf(qEntity.answerStatus) }
                        .getOrDefault(AnswerStatus.PENDING),
                    isBookmarked = qEntity.isBookmarked,
                    isAsramFirstInternal = qEntity.isAsramFirstInternal
                )

                val marksOption = ExamMarksOption.entries.firstOrNull { it.marks == item.marks }
                    ?: ExamMarksOption.FIVE

                val res = generateOrUpdateNote(
                    question = domainQ,
                    subjectName = subjectName,
                    chapterTitle = chapterTitle,
                    marksOption = marksOption,
                    isExplicitUpdate = false
                )

                if (res.isSuccess) {
                    withContext(ioDispatcher) {
                        dao.updateQueueItemStatus(
                            id = item.id,
                            status = PrepQueueStatus.COMPLETED.name,
                            attemptCount = item.attemptCount + 1,
                            lastError = null,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                    completedCount += 1
                } else {
                    val err = res.exceptionOrNull()?.message ?: "Generation failed."
                    withContext(ioDispatcher) {
                        dao.updateQueueItemStatus(
                            id = item.id,
                            status = PrepQueueStatus.FAILED.name,
                            attemptCount = item.attemptCount + 1,
                            lastError = err,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                    failedCount += 1
                }
            }

            _progress.update {
                it.copy(
                    isBatchRunning = false,
                    currentBatchLabel = null,
                    lastBatchMessage = if (failedCount == 0) {
                        "Prepared $completedCount Smart Exam Notes offline in background."
                    } else {
                        "Prepared $completedCount notes; $failedCount failed and can be retried."
                    },
                    lastBatchIsError = completedCount == 0 && failedCount > 0
                )
            }
            return Result.success(completedCount)
        } finally {
            batchMutex.unlock()
        }
    }

    fun clearBatchMessage() {
        _progress.update { it.copy(lastBatchMessage = null, lastBatchIsError = false) }
    }

    private fun encodeSnapshot(entity: SmartExamNoteEntity): String {
        val snap = VerifiedNoteSnapshot(
            level1Understand = entity.level1Understand,
            level2Learn = entity.level2Learn,
            sectionsJson = entity.sectionsJson,
            comparisonTablesJson = entity.comparisonTablesJson,
            flowchartJson = entity.flowchartJson,
            diagramsJson = entity.diagramsJson,
            vivaPearlsJson = entity.vivaPearlsJson,
            diagramRefsJson = entity.diagramRefsJson,
            contentVersion = entity.contentVersion,
            generatedAtEpochMs = entity.generatedAtEpochMs,
            isVerified = entity.isVerified
        )
        return json.encodeToString(VerifiedNoteSnapshot.serializer(), snap)
    }

    private fun SmartExamNoteEntity.toDomain(json: Json): SmartExamNote {
        val sections = runCatching {
            json.decodeFromString(ListSerializer(ExamNoteSection.serializer()), sectionsJson)
        }.getOrDefault(emptyList())
        val tables = runCatching {
            json.decodeFromString(ListSerializer(ComparisonTable.serializer()), comparisonTablesJson)
        }.getOrDefault(emptyList())
        val flowchart = flowchartJson?.let { raw ->
            runCatching { json.decodeFromString(FlowchartBlock.serializer(), raw) }.getOrNull()
        }
        val diagrams = runCatching {
            json.decodeFromString(ListSerializer(MedicalDiagramSpec.serializer()), diagramsJson)
        }.getOrDefault(emptyList())
        val pearls = runCatching {
            json.decodeFromString(ListSerializer(String.serializer()), vivaPearlsJson)
        }.getOrDefault(emptyList())
        val statusEnum = runCatching { NoteGenerationStatus.valueOf(generationStatus) }
            .getOrDefault(NoteGenerationStatus.READY_COMPLETE)

        val relevanceEnum = runCatching {
            com.example.domain.model.NoteRelevanceStatus.valueOf(relevanceStatus)
        }.getOrDefault(com.example.domain.model.NoteRelevanceStatus.VERIFIED)

        return SmartExamNote(
            id = id,
            questionId = questionId,
            marks = marks,
            level1Understand = level1Understand,
            level2Learn = level2Learn,
            sections = sections,
            comparisonTables = tables,
            flowchart = flowchart,
            diagrams = diagrams,
            vivaPearls = pearls,
            isVerified = isVerified,
            generatedAtEpochMs = generatedAtEpochMs,
            originalQuestion = originalQuestion,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            contentVersion = contentVersion,
            generationStatus = statusEnum,
            lastError = lastError,
            hasVerifiedBackup = !verifiedBackupJson.isNullOrBlank(),
            subjectId = subjectId,
            syllabusVersion = syllabusVersion,
            questionFingerprint = questionFingerprint,
            relevanceStatus = relevanceEnum,
            validationNote = validationNote
        )
    }
}
