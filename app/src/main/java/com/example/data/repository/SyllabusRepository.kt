package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.ai.PracticalVivaAiGenerator
import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.backup.BackupRestoreSummary
import com.example.data.backup.MedAsBackupPayload
import com.example.data.backup.OfflineBackupManager
import com.example.data.importer.TmQuestionBankImporter
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterWithCountsRow
import com.example.data.local.FlashcardEntity
import com.example.data.local.LinkedQuestionRow
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsDatabase
import com.example.data.local.PracticalVivaStationEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithLinkCountRow
import com.example.data.local.RevisionBookEntryEntity
import com.example.data.local.RevisionBookEntryRow
import com.example.data.local.SmartExamNoteEntity
import com.example.data.local.StudyPlanTaskEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SubjectWithCountsRow
import com.example.data.local.TimedExamAttemptEntity
import com.example.data.local.TopicEntity
import com.example.data.notes.FirebaseNoteAiBackend
import com.example.data.notes.InbuiltSmartNoteProvider
import com.example.data.notes.NoteAiBackend
import com.example.data.notes.NotePreparationManager
import com.example.data.notes.PreGeneratedNotesSeeder
import com.example.data.notifications.StudyReminderScheduler
import com.example.data.pdf.LargePdfPageExtractor
import com.example.data.pdf.PdfDocumentMetadata
import com.example.data.pdf.RevisionBookExportItem
import com.example.data.pdf.RevisionBookExportSection
import com.example.data.pdf.RevisionBookPdfExporter
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.data.study.SpacedRepetitionScheduler
import com.example.data.viva.PracticalVivaSeeder
import com.example.domain.model.AcademicYear
import com.example.domain.model.AnswerStatus
import com.example.domain.model.BackgroundPrepProgress
import com.example.domain.model.Chapter
import com.example.domain.model.ComparisonTable
import com.example.domain.model.CoverageOverview
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.FlashcardItem
import com.example.domain.model.FlashcardRating
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.LinkedQuestionDetail
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.MockExamRubric
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.NotePrepQueueSummary
import com.example.domain.model.PracticalVivaStation
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionLinkType
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.RevisionBookEntry
import com.example.domain.model.SmartExamNote
import com.example.domain.model.Stage4StudySummary
import com.example.domain.model.StudentPreferences
import com.example.domain.model.StudyPlanPeriod
import com.example.domain.model.StudyPlanTask
import com.example.domain.model.Subject
import com.example.domain.model.SubjectCoverageStat
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimedExamAttempt
import com.example.domain.model.TimedExamQuestionProgress
import com.example.domain.model.TmImportBatch
import com.example.domain.model.Topic
import com.example.domain.model.VivaQuestionItem
import com.example.domain.model.VivaStationCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID

class SyllabusRepository(
    private val context: Context?,
    private val dao: MedAsDao,
    private val preferencesStore: StudentPreferencesDataStore,
    private val importer: TmQuestionBankImporter = TmQuestionBankImporter(context, dao),
    private val noteGenerator: SmartExamNoteGenerator = SmartExamNoteGenerator(context),
    aiBackend: NoteAiBackend = FirebaseNoteAiBackend(noteGenerator),
    private val notesSeeder: PreGeneratedNotesSeeder = PreGeneratedNotesSeeder(context, dao),
    private val prepManager: NotePreparationManager = NotePreparationManager(dao, aiBackend),
    private val vivaAiGenerator: PracticalVivaAiGenerator = PracticalVivaAiGenerator(),
    private val inbuiltNoteProvider: InbuiltSmartNoteProvider = InbuiltSmartNoteProvider(context)
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val importMutex = Mutex()
    @Volatile
    private var officialImportAttempted = false

    val studentPreferences: Flow<StudentPreferences> = preferencesStore.preferencesFlow

    val academicYears: Flow<List<AcademicYear>> = dao.observeAcademicYears().map { list ->
        list.map {
            AcademicYear(
                id = it.id,
                title = it.title,
                shortLabel = it.shortLabel,
                orderIndex = it.orderIndex,
                isTmPrioritized = it.isTmPrioritized,
                description = it.description
            )
        }
    }

    val coverageOverview: Flow<CoverageOverview> = combine(
        dao.observeCoverageStats(),
        dao.observeTotalLinkCount(),
        dao.observeTotalChapterCount(),
        dao.observeTotalTopicCount(),
        dao.observeImportBatchCount()
    ) { stats, linkCount, chapters, topics, batchCount ->
        CoverageOverview(
            totalImportedQuestions = stats.totalTm,
            completedAnswers = stats.completedTm,
            pendingAnswers = stats.pendingTm,
            awaitingVerificationCount = stats.awaitingTm,
            highYieldTotal = stats.highYieldTotal,
            highYieldCompleted = stats.highYieldCompleted,
            additionalSyllabusCount = stats.additionalCount,
            duplicateLinksCount = linkCount / 2,
            totalChapters = chapters,
            totalTopics = topics,
            importedBatchesCount = batchCount
        )
    }

    val totalSubjectCount: Flow<Int> = dao.observeTotalSubjectCount()

    val importBatches: Flow<List<TmImportBatch>> = dao.observeImportBatches().map { list ->
        list.map {
            TmImportBatch(
                id = it.id,
                subjectId = it.subjectId,
                sourceTitle = it.sourceTitle,
                edition = it.edition,
                totalQuestionsParsed = it.totalQuestionsParsed,
                importedAtEpochMs = it.importedAtEpochMs,
                isBundledOfficial = it.isBundledOfficial
            )
        }
    }

    val allQuestions: Flow<List<QuestionItem>> = dao.observeAllQuestions().map { rows ->
        rows.map { it.toDomain() }
    }

    val notePrepQueueSummary: Flow<NotePrepQueueSummary> = dao.observeQueueSummary().map { row ->
        NotePrepQueueSummary(
            totalCount = row.totalCount,
            queuedCount = row.queuedCount,
            inProgressCount = row.inProgressCount,
            completedCount = row.completedCount,
            failedCount = row.failedCount,
            tier1AsramPending = row.tier1Pending,
            tier2HighYieldPending = row.tier2Pending,
            tier3OtherTmPending = row.tier3Pending,
            tier4AdditionalPending = row.tier4Pending
        )
    }

    val backgroundPrepProgress: StateFlow<BackgroundPrepProgress> = prepManager.progress

    val studyPlanTasks: Flow<List<StudyPlanTask>> = dao.observeStudyPlanTasks().map { list ->
        list.map { it.toDomain() }
    }

    val flashcards: Flow<List<FlashcardItem>> = dao.observeFlashcards().map { list ->
        list.map { it.toDomain() }
    }

    val revisionBookEntries: Flow<List<RevisionBookEntry>> = dao.observeRevisionBookEntries().map { rows ->
        rows.map { it.toDomain() }
    }

    val practicalVivaStations: Flow<List<PracticalVivaStation>> = dao.observePracticalVivaStations().map { rows ->
        rows.map { it.toDomain() }
    }

    val timedExamAttempts: Flow<List<TimedExamAttempt>> = dao.observeTimedExamAttempts().map { rows ->
        rows.map { it.toDomain() }
    }

    val stage4StudySummary: Flow<Stage4StudySummary> = combine(
        studyPlanTasks,
        flashcards,
        revisionBookEntries,
        practicalVivaStations,
        timedExamAttempts
    ) { tasks, cards, revisions, stations, attempts ->
        val todayEpochDay = SpacedRepetitionScheduler.currentLocalEpochDay()
        val nowMs = System.currentTimeMillis()
        val todayTasks = tasks.filter { it.scheduledDateEpochDay == todayEpochDay || it.planPeriod == StudyPlanPeriod.DAILY }
        Stage4StudySummary(
            todayPendingTasks = todayTasks.count { !it.isCompleted },
            todayCompletedTasks = todayTasks.count { it.isCompleted },
            dueFlashcards = cards.count { it.nextReviewAtEpochMs <= nowMs },
            difficultFlashcards = cards.count { it.isDifficult },
            totalFlashcards = cards.size,
            revisionBookCount = revisions.size,
            masteredVivaStations = stations.count { it.isMastered },
            totalVivaStations = stations.size,
            completedMockExams = attempts.size
        )
    }

    suspend fun ensureOfficialTmBanksImported() {
        if (officialImportAttempted) return
        importMutex.withLock {
            if (officialImportAttempted) return
            withContext(Dispatchers.IO) {
                MedAsDatabase.seedInitialSyllabus(dao)
                importer.importBundledOfficialBanks()
                notesSeeder.seedPreGeneratedNotesAndQueue()
                PracticalVivaSeeder.seedBundledStationsIfNeeded(dao)
                officialImportAttempted = true
            }
        }
    }

    fun observeAcademicYear(yearId: String): Flow<AcademicYear?> =
        dao.observeAcademicYearById(yearId).map { entity ->
            entity?.let {
                AcademicYear(
                    id = it.id,
                    title = it.title,
                    shortLabel = it.shortLabel,
                    orderIndex = it.orderIndex,
                    isTmPrioritized = it.isTmPrioritized,
                    description = it.description
                )
            }
        }

    fun observeSubjectsByYear(yearId: String): Flow<List<Subject>> =
        dao.observeSubjectsByYear(yearId).map { rows -> rows.map { it.toDomain() } }

    fun observeSubject(subjectId: String): Flow<Subject?> =
        dao.observeSubjectById(subjectId).map { it?.toDomain() }

    fun observeChaptersBySubject(subjectId: String): Flow<List<Chapter>> =
        dao.observeChaptersBySubject(subjectId).map { rows -> rows.map { it.toDomain() } }

    fun observeChapter(chapterId: String): Flow<Chapter?> =
        dao.observeChapterById(chapterId).map { it?.toDomain() }

    fun observeTopicsByChapter(chapterId: String): Flow<List<Topic>> =
        dao.observeTopicsByChapter(chapterId).map { entities ->
            entities.map {
                Topic(
                    id = it.id,
                    chapterId = it.chapterId,
                    title = it.title,
                    orderIndex = it.orderIndex,
                    isHighYieldFocus = it.isHighYieldFocus
                )
            }
        }

    fun observeQuestionsByChapter(chapterId: String): Flow<List<QuestionItem>> =
        dao.observeQuestionsByChapter(chapterId).map { rows -> rows.map { it.toDomain() } }

    fun observeQuestionsBySubject(subjectId: String): Flow<List<QuestionItem>> =
        dao.observeQuestionsBySubject(subjectId).map { rows -> rows.map { it.toDomain() } }

    fun observeQuestion(questionId: String): Flow<QuestionItem?> =
        dao.observeQuestionById(questionId).map { it?.toDomain() }

    fun observeLinkedQuestions(questionId: String): Flow<List<LinkedQuestionDetail>> =
        dao.observeLinkedQuestions(questionId).map { rows -> rows.map { it.toDomain() } }

    fun observeSubjectCoverageStats(yearId: String): Flow<List<SubjectCoverageStat>> =
        combine(
            observeSubjectsByYear(yearId),
            allQuestions
        ) { subjects, questions ->
            val bySubject = questions.groupBy { it.subjectId }
            subjects.map { subject ->
                val list = bySubject[subject.id].orEmpty()
                val tmList = list.filter { it.sourceType == QuestionSourceType.TM_ORIGINAL }
                val additionalCount = list.count { it.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS }
                SubjectCoverageStat(
                    subject = subject,
                    totalTmQuestions = tmList.size,
                    laqCount = tmList.count { it.questionType == QuestionFormatType.LAQ },
                    saqVsaqCount = tmList.count { it.questionType != QuestionFormatType.LAQ },
                    highYieldCount = tmList.count { it.starCount >= 5 },
                    completedAnswers = tmList.count { it.answerStatus == AnswerStatus.COMPLETED },
                    pendingAnswers = tmList.count { it.answerStatus == AnswerStatus.PENDING },
                    awaitingVerificationCount = tmList.count { it.answerStatus == AnswerStatus.AWAITING_VERIFICATION },
                    additionalSyllabusCount = additionalCount
                )
            }
        }

    suspend fun toggleBookmark(questionId: String, isBookmarked: Boolean) {
        dao.updateQuestionBookmark(questionId, isBookmarked)
    }

    suspend fun updateAsramFirstInternal(questionId: String, isAsram: Boolean) {
        prepManager.updateAsramTagAndQueuePriority(questionId, isAsram)
    }

    suspend fun updateAnswerStatus(questionId: String, status: AnswerStatus) {
        dao.updateQuestionAnswerStatus(questionId, status.name)
    }

    fun observeSmartNotesForQuestion(questionId: String): Flow<List<SmartExamNote>> =
        dao.observeSmartNotesForQuestion(questionId).map { list -> list.map { it.toDomain() } }

    fun observeSmartNote(questionId: String, marks: Int): Flow<SmartExamNote?> =
        dao.observeSmartNote(questionId, marks).map { it?.toDomain() }

    /**
     * Resolves an immediate offline-ready 3-level SmartExamNote with diagrams for ANY question & marks option:
     * 1. Saved READY_COMPLETE note in Room for the exact marks option.
     * 2. Saved READY_COMPLETE note in Room for another marks option (scaled cleanly to [marksOption]).
     * 3. Inbuilt textbook compendium / structured syllabus note (never triggers background AI automatically).
     * Returns (note to display, true if from saved Room READY_COMPLETE cache else false if inbuilt).
     */
    fun resolveInstantSmartNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        cachedDbNotes: List<SmartExamNote>
    ): Pair<SmartExamNote, Boolean> = resolveInstantSmartNoteCore(
        question = question,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        marksOption = marksOption,
        cachedDbNotes = cachedDbNotes,
        inbuiltNoteProvider = inbuiltNoteProvider
    )

    fun requestBackgroundCompletionIfNeeded(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ) {
        prepManager.requestBackgroundCompletionIfNeeded(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption
        )
    }

    suspend fun generateOrUpdateSmartNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption,
        isExplicitUpdate: Boolean
    ): Result<SmartExamNote> {
        return prepManager.generateOrUpdateNote(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption,
            isExplicitUpdate = isExplicitUpdate
        )
    }

    suspend fun inspectStudyPdfUri(uri: Uri): Result<PdfDocumentMetadata> {
        val appContext = context ?: return Result.failure(
            IllegalStateException("Android context unavailable to inspect the selected PDF.")
        )
        return LargePdfPageExtractor.inspectPdf(appContext, uri)
    }

    suspend fun renderPdfPagePreview(uri: Uri, pageNumberOneBased: Int): Result<Bitmap> {
        val appContext = context ?: return Result.failure(
            IllegalStateException("Android context unavailable to preview PDF pages.")
        )
        return LargePdfPageExtractor.renderPreviewThumbnail(appContext, uri, pageNumberOneBased)
    }

    suspend fun importSmartNoteFromPdfPages(
        uri: Uri,
        startPageOneBased: Int,
        endPageOneBased: Int,
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): Result<SmartExamNote> {
        val appContext = context ?: return Result.failure(
            IllegalStateException("Android context unavailable to read the selected PDF pages.")
        )
        val bitmaps = LargePdfPageExtractor.extractSelectedPages(
            context = appContext,
            uri = uri,
            startPageOneBased = startPageOneBased,
            endPageOneBased = endPageOneBased
        ).getOrElse { return Result.failure(it) }

        val pageRangeLabel = if (startPageOneBased == endPageOneBased) {
            "Page $startPageOneBased"
        } else {
            "Pages $startPageOneBased-$endPageOneBased"
        }

        return try {
            prepManager.generateOrUpdateNoteFromPdfPages(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption,
                pageBitmaps = bitmaps,
                pageRangeLabel = pageRangeLabel
            )
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    suspend fun importSmartNoteFromPdfUri(
        uri: Uri,
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): Result<SmartExamNote> {
        val appContext = context ?: return Result.failure(
            IllegalStateException("Android context unavailable to read the selected PDF.")
        )
        val bytesResult = withContext(Dispatchers.IO) {
            runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(16 * 1024)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > SmartExamNoteGenerator.MAX_PDF_BYTES) {
                            throw IllegalArgumentException(
                                "PDF exceeds 15 MB direct upload. Use the topic page-range extractor to pick specific pages."
                            )
                        }
                        out.write(buffer, 0, read)
                    }
                    val bytes = out.toByteArray()
                    if (bytes.isEmpty()) {
                        throw IllegalArgumentException("Selected PDF file is empty.")
                    }
                    bytes
                } ?: throw IllegalStateException("Unable to open the selected PDF file.")
            }
        }
        val pdfBytes = bytesResult.getOrElse { return Result.failure(it) }
        return prepManager.generateOrUpdateNoteFromPdf(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption,
            pdfBytes = pdfBytes
        )
    }

    suspend fun generateAndSaveSmartNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): Result<SmartExamNote> {
        return generateOrUpdateSmartNote(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption,
            isExplicitUpdate = false
        )
    }

    suspend fun restorePreviousVerifiedNote(questionId: String, marks: Int): Result<SmartExamNote> {
        return prepManager.restorePreviousVerifiedNote(questionId, marks)
    }

    suspend fun enqueueNotePreparation(question: QuestionItem, marks: Int) {
        prepManager.enqueueQuestion(question, marks)
    }

    suspend fun runNextPreparationBatch(batchSize: Int = 3): Result<Int> {
        return prepManager.runNextBatch(batchSize)
    }

    suspend fun retryFailedPreparationQueue() {
        prepManager.retryFailedQueueItems()
    }

    fun clearPreparationBatchMessage() {
        prepManager.clearBatchMessage()
    }

    suspend fun generateAndAttachDiagramImage(
        questionId: String,
        marks: Int,
        diagramId: String,
        questionText: String,
        subjectName: String
    ): Result<String> {
        val noteEntity = withContext(Dispatchers.IO) {
            val existing = dao.getSmartNoteSync(questionId, marks)
            if (existing != null && existing.generationStatus == NoteGenerationStatus.READY_COMPLETE.name) {
                existing
            } else {
                val qEntity = dao.getQuestionByIdSync(questionId)
                if (qEntity != null) {
                    val chapterTitle = dao.getChapterByIdSync(qEntity.chapterId)?.title ?: "Syllabus"
                    val marksOption = ExamMarksOption.entries.firstOrNull { it.marks == marks } ?: ExamMarksOption.FIVE
                    val inbuilt = inbuiltNoteProvider.buildInbuiltNote(
                        question = qEntity.toDomain(),
                        subjectName = subjectName,
                        chapterTitle = chapterTitle,
                        marksOption = marksOption
                    )
                    val materialized = inbuilt.toEntity(verifiedOverride = existing?.isVerified ?: false)
                    dao.upsertSmartNote(materialized)
                    materialized
                } else {
                    existing
                }
            }
        } ?: return Result.failure(IllegalStateException("Question note could not be prepared for plate rendering."))

        val existingSpecs = decodeDiagrams(noteEntity.diagramsJson)
        val targetSpec = existingSpecs.firstOrNull { it.id == diagramId }
            ?: return Result.failure(IllegalStateException("Selected diagram blueprint was not found."))

        val imagePath = withContext(Dispatchers.IO) {
            noteGenerator.generateDiagramIllustration(
                diagramSpec = targetSpec,
                questionText = questionText,
                subjectName = subjectName
            )
        }.getOrElse { return Result.failure(it) }

        val updatedSpecs = existingSpecs.map { spec ->
            if (spec.id == diagramId) spec.copy(localImagePath = imagePath) else spec
        }
        withContext(Dispatchers.IO) {
            dao.updateSmartNoteDiagrams(
                noteId = noteEntity.id,
                diagramsJson = json.encodeToString(ListSerializer(MedicalDiagramSpec.serializer()), updatedSpecs)
            )
        }
        return Result.success(imagePath)
    }

    suspend fun toggleSmartNoteVerification(
        note: SmartExamNote,
        isVerified: Boolean
    ) {
        withContext(Dispatchers.IO) {
            val existing = dao.getSmartNoteSync(note.questionId, note.marks)
            if (existing == null || existing.generationStatus == NoteGenerationStatus.BASIC_PREPARED.name) {
                dao.upsertSmartNote(note.toEntity(verifiedOverride = isVerified))
            } else {
                dao.updateSmartNoteVerified(existing.id, isVerified)
            }
            dao.updateQuestionAnswerStatus(
                questionId = note.questionId,
                status = if (isVerified) AnswerStatus.COMPLETED.name else AnswerStatus.AWAITING_VERIFICATION.name
            )
        }
    }

    suspend fun toggleSmartNoteVerification(
        noteId: String,
        questionId: String,
        isVerified: Boolean
    ) {
        withContext(Dispatchers.IO) {
            dao.updateSmartNoteVerified(noteId, isVerified)
            dao.updateQuestionAnswerStatus(
                questionId = questionId,
                status = if (isVerified) AnswerStatus.COMPLETED.name else AnswerStatus.AWAITING_VERIFICATION.name
            )
        }
    }

    suspend fun addAdditionalSyllabusQuestion(
        subjectId: String,
        chapterId: String,
        topicId: String? = null,
        text: String,
        questionType: QuestionFormatType,
        marksHint: String? = null
    ): Result<String> {
        val cleanText = text.trim()
        if (cleanText.length < 5) {
            return Result.failure(IllegalArgumentException("Please enter a complete syllabus question (at least 5 characters)."))
        }
        val normKey = TmQuestionBankImporter.normalizeQuestionKey(cleanText)
        val existingInSubject = withContext(Dispatchers.IO) {
            dao.getQuestionsBySubjectSync(subjectId)
        }
        if (existingInSubject.any { it.chapterId == chapterId && it.normalizedKey == normKey && normKey.isNotEmpty() }) {
            return Result.failure(IllegalStateException("A similar question already exists in this chapter."))
        }

        val id = "add_q_${UUID.randomUUID().toString().take(8)}"
        val tags = TmQuestionBankImporter.inferCategoryTags(
            text = cleanText,
            questionType = questionType,
            starCount = 0
        ) + "Additional Syllabus-Based"

        val nextOrder = dao.maxQuestionOrder(chapterId) + 1
        val entity = QuestionEntity(
            id = id,
            subjectId = subjectId,
            chapterId = chapterId,
            topicId = topicId,
            importBatchId = null,
            sourceType = QuestionSourceType.ADDITIONAL_SYLLABUS.name,
            originalText = cleanText,
            normalizedKey = normKey,
            questionType = questionType.name,
            starCount = 0,
            originalStarMark = "",
            importanceLabel = "Additional Syllabus",
            marksHint = marksHint?.trim()?.takeIf { it.isNotEmpty() },
            remarks = "Added under ADDITIONAL SYLLABUS-BASED QUESTIONS (no TM star rating).",
            categoryTags = tags.distinct().joinToString("|"),
            sourcePage = 0,
            orderIndex = nextOrder,
            answerStatus = AnswerStatus.PENDING.name,
            isBookmarked = false
        )
        withContext(Dispatchers.IO) {
            dao.insertQuestion(entity)
            importer.rebuildSimilarityLinks()
            notesSeeder.seedPreGeneratedNotesAndQueue()
        }
        return Result.success(id)
    }

    suspend fun importCustomTmUri(
        uri: Uri,
        subjectId: String,
        customTitle: String? = null
    ): Result<TmImportBatch> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext Result.failure(
            IllegalStateException("Android context unavailable for file import.")
        )
        runCatching {
            val resolvedName = customTitle?.trim()?.takeIf { it.isNotEmpty() }
                ?: queryDisplayName(appContext, uri)
                ?: "Custom TM Question File"

            val rawText = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > MAX_CUSTOM_IMPORT_BYTES) {
                    throw IllegalArgumentException("File exceeds 2 MB limit for text TM import.")
                }
                bytes.toString(Charsets.UTF_8)
            } ?: throw IllegalStateException("Unable to read the selected document.")

            if (rawText.isBlank()) {
                throw IllegalArgumentException("Selected file is empty.")
            }

            MedAsDatabase.seedInitialSyllabus(dao)
            val batch = importer.importCustomTmText(
                subjectId = subjectId,
                sourceTitle = resolvedName,
                rawText = rawText
            ).getOrThrow()
            notesSeeder.seedPreGeneratedNotesAndQueue()
            batch
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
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

    suspend fun addCustomSubject(
        yearId: String,
        name: String,
        shortCode: String,
        description: String,
        isTmSupported: Boolean
    ): Result<Unit> {
        val cleanName = name.trim()
        val cleanCode = shortCode.trim().uppercase()
        if (cleanName.isBlank() || cleanCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Subject name and code are required."))
        }
        val existing = dao.countSubjectsWithName(yearId, cleanName)
        if (existing > 0) {
            return Result.failure(IllegalStateException("A subject named \"$cleanName\" already exists in this academic year."))
        }
        val nextOrder = dao.maxSubjectOrder(yearId) + 1
        dao.insertSubject(
            SubjectEntity(
                id = "subj_custom_${UUID.randomUUID().toString().take(8)}",
                yearId = yearId,
                name = cleanName,
                shortCode = cleanCode.take(6),
                description = description.trim().ifBlank { "Custom MBBS study subject." },
                isTmSupported = isTmSupported,
                isCustom = true,
                orderIndex = nextOrder
            )
        )
        return Result.success(Unit)
    }

    suspend fun addChapter(subjectId: String, title: String): Result<Unit> {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Chapter title cannot be empty."))
        }
        val existing = dao.countChaptersWithTitle(subjectId, cleanTitle)
        if (existing > 0) {
            return Result.failure(IllegalStateException("Chapter \"$cleanTitle\" already exists in this subject."))
        }
        val nextOrder = dao.maxChapterOrder(subjectId) + 1
        dao.insertChapter(
            ChapterEntity(
                id = "chap_${UUID.randomUUID().toString().take(8)}",
                subjectId = subjectId,
                title = cleanTitle,
                orderIndex = nextOrder,
                isCustom = true
            )
        )
        return Result.success(Unit)
    }

    suspend fun deleteCustomChapter(chapterId: String) {
        dao.deleteCustomChapter(chapterId)
    }

    suspend fun addTopic(chapterId: String, title: String, isHighYieldFocus: Boolean): Result<Unit> {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Topic title cannot be empty."))
        }
        val existing = dao.countTopicsWithTitle(chapterId, cleanTitle)
        if (existing > 0) {
            return Result.failure(IllegalStateException("Topic \"$cleanTitle\" already exists in this chapter."))
        }
        val nextOrder = dao.maxTopicOrder(chapterId) + 1
        dao.insertTopic(
            TopicEntity(
                id = "topic_${UUID.randomUUID().toString().take(8)}",
                chapterId = chapterId,
                title = cleanTitle,
                orderIndex = nextOrder,
                isHighYieldFocus = isHighYieldFocus
            )
        )
        return Result.success(Unit)
    }

    suspend fun deleteTopic(topicId: String) {
        dao.deleteTopic(topicId)
    }

    suspend fun completeOnboarding(
        studentName: String,
        universityName: String,
        activeYearId: String,
        dailyTargetHours: Int,
        defaultMarks: ExamMarksOption,
        themeMode: ThemeMode
    ) {
        preferencesStore.completeOnboarding(
            studentName = studentName,
            universityName = universityName,
            activeYearId = activeYearId,
            dailyTargetHours = dailyTargetHours,
            defaultMarks = defaultMarks,
            themeMode = themeMode
        )
    }

    suspend fun updateProfile(studentName: String, universityName: String, examLabel: String) =
        preferencesStore.updateProfile(studentName, universityName, examLabel)

    suspend fun updateActiveYear(yearId: String) =
        preferencesStore.updateActiveYear(yearId)

    suspend fun updateDailyTargetHours(hours: Int) =
        preferencesStore.updateDailyTargetHours(hours)

    suspend fun updateDefaultMarks(marksOption: ExamMarksOption) =
        preferencesStore.updateDefaultMarks(marksOption)

    suspend fun updatePreferredLevel(level: ExplanationLevel) =
        preferencesStore.updatePreferredLevel(level)

    suspend fun updateThemeMode(themeMode: ThemeMode) =
        preferencesStore.updateThemeMode(themeMode)

    suspend fun reopenOnboarding() =
        preferencesStore.setOnboardingCompleted(false)

    private fun SubjectWithCountsRow.toDomain() = Subject(
        id = id,
        yearId = yearId,
        name = name,
        shortCode = shortCode,
        description = description,
        isTmSupported = isTmSupported,
        isCustom = isCustom,
        orderIndex = orderIndex,
        chapterCount = chapterCount,
        topicCount = topicCount,
        questionCount = questionCount,
        completedCount = completedCount,
        highYieldCount = highYieldCount
    )

    private fun ChapterWithCountsRow.toDomain() = Chapter(
        id = id,
        subjectId = subjectId,
        title = title,
        orderIndex = orderIndex,
        isCustom = isCustom,
        topicCount = topicCount,
        questionCount = questionCount,
        completedCount = completedCount,
        highYieldCount = highYieldCount
    )

    private fun QuestionWithLinkCountRow.toDomain() = QuestionItem(
        id = id,
        subjectId = subjectId,
        chapterId = chapterId,
        topicId = topicId,
        importBatchId = importBatchId,
        sourceType = runCatching { QuestionSourceType.valueOf(sourceType) }.getOrDefault(QuestionSourceType.TM_ORIGINAL),
        originalText = originalText,
        questionType = runCatching { QuestionFormatType.valueOf(questionType) }.getOrDefault(QuestionFormatType.SAQ_VSAQ),
        starCount = starCount,
        originalStarMark = originalStarMark,
        importanceLabel = importanceLabel,
        marksHint = marksHint,
        remarks = remarks,
        categoryTags = categoryTags.split('|').filter { it.isNotBlank() },
        sourcePage = sourcePage,
        orderIndex = orderIndex,
        answerStatus = runCatching { AnswerStatus.valueOf(answerStatus) }.getOrDefault(AnswerStatus.PENDING),
        isBookmarked = isBookmarked,
        linkedCount = linkedCount,
        isAsramFirstInternal = isAsramFirstInternal,
        hasCachedNote = hasCachedNote
    )

    private fun LinkedQuestionRow.toDomain() = LinkedQuestionDetail(
        linkId = linkId,
        linkType = runCatching { QuestionLinkType.valueOf(linkType) }.getOrDefault(QuestionLinkType.OVERLAPPING),
        similarityScore = similarityScore,
        note = note,
        relatedQuestion = QuestionItem(
            id = id,
            subjectId = subjectId,
            chapterId = chapterId,
            topicId = topicId,
            importBatchId = importBatchId,
            sourceType = runCatching { QuestionSourceType.valueOf(sourceType) }.getOrDefault(QuestionSourceType.TM_ORIGINAL),
            originalText = originalText,
            questionType = runCatching { QuestionFormatType.valueOf(questionType) }.getOrDefault(QuestionFormatType.SAQ_VSAQ),
            starCount = starCount,
            originalStarMark = originalStarMark,
            importanceLabel = importanceLabel,
            marksHint = marksHint,
            remarks = remarks,
            categoryTags = categoryTags.split('|').filter { it.isNotBlank() },
            sourcePage = sourcePage,
            orderIndex = orderIndex,
            answerStatus = runCatching { AnswerStatus.valueOf(answerStatus) }.getOrDefault(AnswerStatus.PENDING),
            isBookmarked = isBookmarked,
            linkedCount = 0,
            isAsramFirstInternal = isAsramFirstInternal
        ),
        relatedChapterTitle = relatedChapterTitle,
        relatedSubjectName = relatedSubjectName
    )

    private fun SmartExamNoteEntity.toDomain(): SmartExamNote {
        val sections = runCatching {
            json.decodeFromString(ListSerializer(ExamNoteSection.serializer()), sectionsJson)
        }.getOrDefault(emptyList())
        val tables = runCatching {
            json.decodeFromString(ListSerializer(ComparisonTable.serializer()), comparisonTablesJson)
        }.getOrDefault(emptyList())
        val flowchart = flowchartJson?.let { raw ->
            runCatching { json.decodeFromString(FlowchartBlock.serializer(), raw) }.getOrNull()
        }
        val diagrams = decodeDiagrams(diagramsJson)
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

    // --- Stage 4: Study Planner ---
    suspend fun addStudyPlanTask(
        title: String,
        subjectId: String?,
        subjectName: String,
        questionId: String? = null,
        planPeriod: StudyPlanPeriod,
        scheduledDateEpochDay: Long = SpacedRepetitionScheduler.currentLocalEpochDay(),
        targetMinutes: Int = 45,
        reminderEnabled: Boolean = false,
        reminderHour: Int = 19,
        reminderMinute: Int = 0,
        notes: String = ""
    ): Result<String> {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Study task title cannot be empty."))
        }
        val id = "plan_${UUID.randomUUID().toString().take(8)}"
        val safeHour = reminderHour.coerceIn(0, 23)
        val safeMinute = reminderMinute.coerceIn(0, 59)
        withContext(Dispatchers.IO) {
            dao.upsertStudyPlanTask(
                StudyPlanTaskEntity(
                    id = id,
                    title = cleanTitle,
                    subjectId = subjectId,
                    subjectName = subjectName.trim(),
                    questionId = questionId,
                    planPeriod = planPeriod.name,
                    scheduledDateEpochDay = scheduledDateEpochDay,
                    targetMinutes = targetMinutes.coerceIn(10, 480),
                    isCompleted = false,
                    reminderEnabled = reminderEnabled,
                    reminderHour = safeHour,
                    reminderMinute = safeMinute,
                    notes = notes.trim(),
                    createdAtEpochMs = System.currentTimeMillis()
                )
            )
            if (reminderEnabled && context != null) {
                StudyReminderScheduler.scheduleTaskReminder(
                    context = context,
                    taskId = id,
                    title = cleanTitle,
                    subjectName = subjectName.trim(),
                    hour = safeHour,
                    minute = safeMinute
                )
            }
        }
        return Result.success(id)
    }

    suspend fun toggleStudyPlanTaskCompleted(taskId: String, completed: Boolean) {
        withContext(Dispatchers.IO) {
            dao.updateStudyPlanTaskCompleted(
                taskId = taskId,
                isCompleted = completed,
                completedAtEpochMs = if (completed) System.currentTimeMillis() else null
            )
            if (completed && context != null) {
                StudyReminderScheduler.cancelTaskReminder(context, taskId)
            }
        }
    }

    suspend fun deleteStudyPlanTask(taskId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteStudyPlanTask(taskId)
            if (context != null) {
                StudyReminderScheduler.cancelTaskReminder(context, taskId)
            }
        }
    }

    // --- Stage 4: Flashcards & Spaced Repetition ---
    suspend fun createFlashcardFromQuestion(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        customFront: String? = null,
        customBack: String? = null
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            val existing = dao.getFlashcardByQuestionIdSync(question.id)
            if (existing != null) {
                return@withContext Result.success(existing.id)
            }
            val cachedNote = dao.getSmartNotesForQuestionSyncOrNull(question.id)
                ?.takeIf { it.generationStatus == NoteGenerationStatus.READY_COMPLETE.name }
                ?.toDomain()
                ?.takeIf { candidate ->
                    candidate.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.VERIFIED &&
                        com.example.data.notes.QuestionContentValidator.validateNoteAgainstQuestion(question, candidate).isValid
                }
            val resolvedNote = cachedNote ?: inbuiltNoteProvider.buildInbuiltNote(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = if (question.questionType == QuestionFormatType.LAQ) ExamMarksOption.TEN else ExamMarksOption.FIVE
            )
            val diagram = resolvedNote.diagrams.firstOrNull()
            val backText = customBack?.trim()?.takeIf { it.isNotBlank() }
                ?: buildFlashcardBackFromDomainNote(resolvedNote)

            val id = "fc_${UUID.randomUUID().toString().take(8)}"
            val now = System.currentTimeMillis()
            dao.upsertFlashcard(
                FlashcardEntity(
                    id = id,
                    questionId = question.id,
                    subjectId = question.subjectId,
                    subjectName = subjectName,
                    chapterTitle = chapterTitle,
                    frontPrompt = customFront?.trim()?.takeIf { it.isNotBlank() } ?: question.originalText,
                    backAnswer = backText,
                    diagramJson = diagram?.let {
                        json.encodeToString(MedicalDiagramSpec.serializer(), it)
                    },
                    isDifficult = question.starCount >= 5,
                    repetitions = 0,
                    intervalDays = 0,
                    easeFactor = 2.5f,
                    nextReviewAtEpochMs = now,
                    createdAtEpochMs = now
                )
            )
            Result.success(id)
        }
    }

    suspend fun autoCreateFlashcardsFromCachedNotes(limit: Int = 8): Result<Int> {
        return withContext(Dispatchers.IO) {
            val existingCards = dao.getAllFlashcardsSync().mapNotNull { it.questionId }.toSet()
            val allQuestions = dao.getAllQuestionsSync().associateBy { it.id }
            val readyNotes = dao.getAllSmartNotesSync()
                .filter { it.questionId !in existingCards && it.generationStatus == NoteGenerationStatus.READY_COMPLETE.name }
                .take(limit)

            if (readyNotes.isEmpty()) {
                return@withContext Result.success(0)
            }

            val now = System.currentTimeMillis()
            val newCards = readyNotes.mapNotNull { note ->
                val q = allQuestions[note.questionId] ?: return@mapNotNull null
                val domainNote = note.toDomain()
                val validation = com.example.data.notes.QuestionContentValidator.validateNoteAgainstQuestion(q.toDomain(), domainNote)
                if (!validation.isValid || domainNote.relevanceStatus != com.example.domain.model.NoteRelevanceStatus.VERIFIED) {
                    return@mapNotNull null
                }
                val diagram = decodeDiagrams(note.diagramsJson).firstOrNull()
                val sections = runCatching {
                    json.decodeFromString(ListSerializer(ExamNoteSection.serializer()), note.sectionsJson)
                }.getOrDefault(emptyList())
                val backSummary = buildString {
                    if (note.level1Understand.isNotBlank()) {
                        append(note.level1Understand.trim())
                    }
                    sections.take(3).forEach { sec ->
                        append("\n\n• ").append(sec.heading).append(": ")
                        append(sec.summary.ifBlank { sec.bulletPoints.firstOrNull().orEmpty() })
                    }
                }.trim().ifBlank { note.level2Learn }

                FlashcardEntity(
                    id = "fc_${UUID.randomUUID().toString().take(8)}",
                    questionId = q.id,
                    subjectId = q.subjectId,
                    subjectName = note.subjectName,
                    chapterTitle = note.chapterTitle,
                    frontPrompt = q.originalText,
                    backAnswer = backSummary,
                    diagramJson = diagram?.let { json.encodeToString(MedicalDiagramSpec.serializer(), it) },
                    isDifficult = q.starCount >= 5,
                    repetitions = 0,
                    intervalDays = 0,
                    easeFactor = 2.5f,
                    nextReviewAtEpochMs = now,
                    createdAtEpochMs = now
                )
            }
            if (newCards.isNotEmpty()) {
                dao.insertFlashcardsIgnore(newCards)
            }
            Result.success(newCards.size)
        }
    }

    suspend fun createCustomFlashcard(
        subjectId: String?,
        subjectName: String,
        chapterTitle: String,
        frontPrompt: String,
        backAnswer: String,
        markDifficult: Boolean
    ): Result<String> {
        val front = frontPrompt.trim()
        val back = backAnswer.trim()
        if (front.length < 3 || back.length < 3) {
            return Result.failure(IllegalArgumentException("Both front prompt and back answer are required."))
        }
        val id = "fc_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        withContext(Dispatchers.IO) {
            dao.upsertFlashcard(
                FlashcardEntity(
                    id = id,
                    questionId = null,
                    subjectId = subjectId,
                    subjectName = subjectName.ifBlank { "Custom" },
                    chapterTitle = chapterTitle.ifBlank { "Personal Flashcard" },
                    frontPrompt = front,
                    backAnswer = back,
                    diagramJson = null,
                    isDifficult = markDifficult,
                    repetitions = 0,
                    intervalDays = 0,
                    easeFactor = 2.5f,
                    nextReviewAtEpochMs = now,
                    createdAtEpochMs = now
                )
            )
        }
        return Result.success(id)
    }

    suspend fun reviewFlashcard(cardId: String, rating: FlashcardRating) {
        withContext(Dispatchers.IO) {
            val current = dao.getFlashcardByIdSync(cardId) ?: return@withContext
            val updated = SpacedRepetitionScheduler.scheduleNext(current, rating)
            dao.upsertFlashcard(updated)
        }
    }

    suspend fun toggleFlashcardDifficult(cardId: String, isDifficult: Boolean) {
        withContext(Dispatchers.IO) {
            dao.updateFlashcardDifficult(cardId, isDifficult)
        }
    }

    suspend fun deleteFlashcard(cardId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteFlashcard(cardId)
        }
    }

    // --- Stage 4: Revision Book & PDF Export ---
    fun observeIsInRevisionBook(questionId: String): Flow<Boolean> =
        dao.observeIsInRevisionBook(questionId)

    suspend fun saveToRevisionBook(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marks: Int,
        personalNotes: String = ""
    ): Result<Unit> {
        withContext(Dispatchers.IO) {
            val existing = dao.getRevisionBookEntryByQuestionIdSync(question.id)
            val now = System.currentTimeMillis()
            val entry = if (existing != null) {
                existing.copy(
                    marks = marks,
                    personalNotes = if (personalNotes.isNotBlank()) personalNotes.trim() else existing.personalNotes,
                    updatedAtEpochMs = now
                )
            } else {
                RevisionBookEntryEntity(
                    id = "rev_${UUID.randomUUID().toString().take(8)}",
                    questionId = question.id,
                    subjectId = question.subjectId,
                    subjectName = subjectName,
                    chapterTitle = chapterTitle,
                    originalQuestion = question.originalText,
                    marks = marks,
                    personalNotes = personalNotes.trim(),
                    savedAtEpochMs = now,
                    updatedAtEpochMs = now
                )
            }
            dao.upsertRevisionBookEntry(entry)
            dao.updateQuestionBookmark(question.id, true)
        }
        return Result.success(Unit)
    }

    suspend fun updateRevisionPersonalNotes(questionId: String, personalNotes: String) {
        withContext(Dispatchers.IO) {
            dao.updateRevisionPersonalNotes(
                questionId = questionId,
                notes = personalNotes.trim(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun removeFromRevisionBook(questionId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteRevisionBookEntryByQuestionId(questionId)
        }
    }

    suspend fun exportRevisionBookPdfToUri(
        uri: Uri,
        subjectFilterId: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext Result.failure(
            IllegalStateException("Android context unavailable to export PDF.")
        )
        runCatching {
            val prefs = studentPreferences.first()
            val entries = dao.getAllRevisionBookEntriesSync()
                .filter { subjectFilterId == null || it.subjectId == subjectFilterId }
            if (entries.isEmpty()) {
                throw IllegalArgumentException("Save at least one question to your Revision Book before exporting PDF.")
            }
            val questionsById = dao.getAllQuestionsSync().associateBy { it.id }
            val chaptersById = dao.getAllChaptersSync().associateBy { it.id }
            val allNotes = dao.getAllSmartNotesSync().groupBy { it.questionId }

            val exportItems = entries.map { entry ->
                val q = questionsById[entry.questionId]
                val notesList = allNotes[entry.questionId].orEmpty()
                    .filter { it.generationStatus == NoteGenerationStatus.READY_COMPLETE.name }
                val matchedEntity = notesList.firstOrNull { it.marks == entry.marks } ?: notesList.firstOrNull()
                val matchedDomain = matchedEntity?.toDomain()?.takeIf { candidate ->
                    q == null || (
                        candidate.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.VERIFIED &&
                            com.example.data.notes.QuestionContentValidator.validateNoteAgainstQuestion(q.toDomain(), candidate).isValid
                        )
                }
                val resolvedNote = when {
                    matchedDomain != null -> matchedDomain
                    q != null -> {
                        val marksOpt = ExamMarksOption.entries.firstOrNull { it.marks == entry.marks } ?: ExamMarksOption.FIVE
                        val chTitle = chaptersById[q.chapterId]?.title ?: entry.chapterTitle
                        inbuiltNoteProvider.buildInbuiltNote(
                            question = q.toDomain(),
                            subjectName = entry.subjectName,
                            chapterTitle = chTitle,
                            marksOption = marksOpt
                        )
                    }
                    else -> null
                }

                val sections = resolvedNote?.sections.orEmpty().map { sec ->
                    RevisionBookExportSection(
                        heading = sec.heading,
                        summary = sec.summary,
                        bulletPoints = sec.bulletPoints,
                        keyTerms = sec.keyTerms
                    )
                }
                val diagrams = resolvedNote?.diagrams.orEmpty()
                val pearls = resolvedNote?.vivaPearls.orEmpty()

                RevisionBookExportItem(
                    originalQuestion = entry.originalQuestion,
                    subjectName = entry.subjectName,
                    chapterTitle = entry.chapterTitle,
                    starMark = q?.originalStarMark.orEmpty(),
                    marks = resolvedNote?.marks ?: entry.marks,
                    personalNotes = entry.personalNotes,
                    level1Summary = resolvedNote?.level1Understand.orEmpty(),
                    sections = sections,
                    diagramTitles = diagrams.map { "${it.title} (${it.category})" },
                    vivaPearls = pearls
                )
            }

            appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                RevisionBookPdfExporter.exportToStream(
                    items = exportItems,
                    studentName = prefs.studentName,
                    universityName = prefs.universityName,
                    outputStream = stream
                ).getOrThrow()
            } ?: throw IllegalStateException("Unable to open destination file for PDF export.")
        }
    }

    // --- Stage 4: Offline Backup & Restore ---
    suspend fun exportBackupToUri(uri: Uri): Result<MedAsBackupPayload> {
        val appContext = context ?: return Result.failure(
            IllegalStateException("Android context unavailable to export backup.")
        )
        return OfflineBackupManager.exportBackupToUri(appContext, dao, uri)
    }

    suspend fun restoreBackupFromUri(uri: Uri): Result<BackupRestoreSummary> {
        val appContext = context ?: return Result.failure(
            IllegalStateException("Android context unavailable to restore backup.")
        )
        return OfflineBackupManager.restoreBackupFromUri(appContext, dao, uri)
    }

    // --- Stage 5: Practical, Viva & Timed Mock Exams ---
    suspend fun toggleVivaStationMastered(stationId: String, mastered: Boolean) {
        withContext(Dispatchers.IO) {
            dao.updatePracticalVivaMastered(stationId, mastered)
        }
    }

    suspend fun generateAiVivaStation(
        subjectId: String,
        subjectName: String,
        category: VivaStationCategory,
        topicOrInstrument: String
    ): Result<PracticalVivaStation> {
        val res = vivaAiGenerator.generateVivaStation(
            subjectId = subjectId,
            subjectName = subjectName,
            category = category,
            topicOrInstrument = topicOrInstrument
        )
        res.onSuccess { station ->
            withContext(Dispatchers.IO) {
                dao.upsertPracticalVivaStation(station.toEntity())
            }
        }
        return res
    }

    suspend fun buildMockExamPaper(
        subjectId: String?,
        laqCount: Int,
        saqCount: Int,
        highYieldOnly: Boolean
    ): List<TimedExamQuestionProgress> = withContext(Dispatchers.IO) {
        val pool = dao.getAllQuestionsSync()
            .filter { subjectId == null || it.subjectId == subjectId }
            .filter { !highYieldOnly || it.starCount >= 5 }
            .ifEmpty {
                dao.getAllQuestionsSync().filter { subjectId == null || it.subjectId == subjectId }
            }

        val prioritized = pool.sortedWith(
            compareByDescending<QuestionEntity> { it.isAsramFirstInternal }
                .thenByDescending { it.starCount }
                .thenBy { it.orderIndex }
        )

        val laqs = prioritized
            .filter { it.questionType == QuestionFormatType.LAQ.name }
            .ifEmpty { prioritized }
            .shuffled()
            .take(laqCount)

        val usedIds = laqs.map { it.id }.toMutableSet()
        val saqs = prioritized
            .filter { it.id !in usedIds && it.questionType != QuestionFormatType.LAQ.name }
            .ifEmpty { prioritized.filter { it.id !in usedIds } }
            .shuffled()
            .take(saqCount)

        val selectedLaq = laqs.map { q ->
            TimedExamQuestionProgress(
                questionId = q.id,
                originalText = q.originalText,
                marks = 10,
                starMark = q.originalStarMark
            )
        }
        val selectedSaq = saqs.map { q ->
            TimedExamQuestionProgress(
                questionId = q.id,
                originalText = q.originalText,
                marks = 5,
                starMark = q.originalStarMark
            )
        }
        selectedLaq + selectedSaq
    }

    suspend fun getMockExamEvaluationRubric(
        questionId: String,
        marks: Int
    ): MockExamRubric = withContext(Dispatchers.IO) {
        val qEntity = dao.getQuestionByIdSync(questionId)
        val cachedDomain = (dao.getSmartNoteSync(questionId, marks)
            ?: dao.getSmartNotesForQuestionSyncOrNull(questionId))
            ?.takeIf { it.generationStatus == NoteGenerationStatus.READY_COMPLETE.name }
            ?.toDomain()
            ?.takeIf { candidate ->
                qEntity == null || (
                    candidate.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.VERIFIED &&
                        com.example.data.notes.QuestionContentValidator.validateNoteAgainstQuestion(qEntity.toDomain(), candidate).isValid
                    )
            }
        val resolvedNote = if (cachedDomain != null) {
            cachedDomain
        } else if (qEntity != null) {
            val subjName = dao.getSubjectByIdSync(qEntity.subjectId)?.name ?: "MBBS"
            val chTitle = dao.getChapterByIdSync(qEntity.chapterId)?.title ?: "Syllabus"
            val marksOpt = ExamMarksOption.entries.firstOrNull { it.marks == marks } ?: ExamMarksOption.FIVE
            inbuiltNoteProvider.buildInbuiltNote(
                question = qEntity.toDomain(),
                subjectName = subjName,
                chapterTitle = chTitle,
                marksOption = marksOpt
            )
        } else {
            null
        }

        if (resolvedNote != null) {
            val headings = resolvedNote.sections.map { it.heading }.filter { it.isNotBlank() }
            val diagrams = resolvedNote.diagrams.map { "${it.title} (${it.category})" }
            MockExamRubric(
                questionId = questionId,
                expectedHeadings = headings.ifEmpty { defaultMbbsRubricHeadings(marks) },
                expectedDiagrams = diagrams,
                quickSummary = resolvedNote.level1Understand.ifBlank { resolvedNote.level2Learn },
                hasCachedNote = true
            )
        } else {
            MockExamRubric(
                questionId = questionId,
                expectedHeadings = defaultMbbsRubricHeadings(marks),
                expectedDiagrams = listOf("Relevant labelled anatomical / mechanism diagram"),
                quickSummary = "Score yourself against standard MBBS University theory headings and compulsory labelled diagrams.",
                hasCachedNote = false
            )
        }
    }

    suspend fun saveTimedExamAttempt(
        title: String,
        subjectId: String?,
        subjectName: String,
        durationMinutes: Int,
        items: List<TimedExamQuestionProgress>
    ): Result<String> {
        if (items.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cannot save an empty exam attempt."))
        }
        val id = "mock_${UUID.randomUUID().toString().take(8)}"
        val totalMarks = items.sumOf { it.marks }
        val scoredMarks = items.sumOf { it.selfScoreOutOfMarks.coerceIn(0, it.marks) }
        withContext(Dispatchers.IO) {
            dao.insertTimedExamAttempt(
                TimedExamAttemptEntity(
                    id = id,
                    title = title,
                    subjectId = subjectId,
                    subjectName = subjectName,
                    totalMarks = totalMarks,
                    durationMinutes = durationMinutes,
                    scoredMarks = scoredMarks,
                    completedAtEpochMs = System.currentTimeMillis(),
                    itemsJson = json.encodeToString(
                        ListSerializer(TimedExamQuestionProgress.serializer()),
                        items
                    )
                )
            )
        }
        return Result.success(id)
    }

    private fun defaultMbbsRubricHeadings(marks: Int): List<String> =
        if (marks >= 10) {
            listOf(
                "Definition & Classification",
                "Etiology & Risk Factors",
                "Pathogenesis / Pathophysiology",
                "Clinical Features",
                "Investigations",
                "Management / Treatment & Complications"
            )
        } else {
            listOf(
                "Definition / Introduction",
                "Etiology & Key Features",
                "Investigations / Diagnosis",
                "Management & Clinical Pearl"
            )
        }

    private suspend fun MedAsDao.getSmartNotesForQuestionSyncOrNull(questionId: String): SmartExamNoteEntity? {
        return getSmartNoteSync(questionId, 10)
            ?: getSmartNoteSync(questionId, 5)
            ?: getSmartNoteSync(questionId, 15)
            ?: getSmartNoteSync(questionId, 3)
            ?: getSmartNoteSync(questionId, 2)
    }

    private fun buildFlashcardBackFromDomainNote(note: SmartExamNote): String {
        return buildString {
            if (note.level1Understand.isNotBlank()) {
                append(note.level1Understand.trim())
            }
            note.sections.take(3).forEach { sec ->
                append("\n\n• ").append(sec.heading).append(": ")
                append(sec.summary.ifBlank { sec.bulletPoints.firstOrNull().orEmpty() })
            }
        }.trim().ifBlank { note.level2Learn }
    }

    private fun QuestionEntity.toDomain() = QuestionItem(
        id = id,
        subjectId = subjectId,
        chapterId = chapterId,
        topicId = topicId,
        importBatchId = importBatchId,
        sourceType = runCatching { QuestionSourceType.valueOf(sourceType) }.getOrDefault(QuestionSourceType.TM_ORIGINAL),
        originalText = originalText,
        questionType = runCatching { QuestionFormatType.valueOf(questionType) }.getOrDefault(QuestionFormatType.SAQ_VSAQ),
        starCount = starCount,
        originalStarMark = originalStarMark,
        importanceLabel = importanceLabel,
        marksHint = marksHint,
        remarks = remarks,
        categoryTags = categoryTags.split('|').filter { it.isNotBlank() },
        sourcePage = sourcePage,
        orderIndex = orderIndex,
        answerStatus = runCatching { AnswerStatus.valueOf(answerStatus) }.getOrDefault(AnswerStatus.PENDING),
        isBookmarked = isBookmarked,
        linkedCount = 0,
        isAsramFirstInternal = isAsramFirstInternal,
        hasCachedNote = false
    )

    private fun SmartExamNote.toEntity(verifiedOverride: Boolean = isVerified) = SmartExamNoteEntity(
        id = id,
        questionId = questionId,
        marks = marks,
        level1Understand = level1Understand,
        level2Learn = level2Learn,
        sectionsJson = json.encodeToString(ListSerializer(ExamNoteSection.serializer()), sections),
        comparisonTablesJson = json.encodeToString(ListSerializer(ComparisonTable.serializer()), comparisonTables),
        flowchartJson = flowchart?.let { json.encodeToString(FlowchartBlock.serializer(), it) },
        diagramsJson = json.encodeToString(ListSerializer(MedicalDiagramSpec.serializer()), diagrams),
        vivaPearlsJson = json.encodeToString(ListSerializer(String.serializer()), vivaPearls),
        isVerified = verifiedOverride,
        generatedAtEpochMs = System.currentTimeMillis(),
        originalQuestion = originalQuestion,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        diagramRefsJson = json.encodeToString(ListSerializer(String.serializer()), diagrams.map { it.id }),
        contentVersion = contentVersion,
        generationStatus = NoteGenerationStatus.READY_COMPLETE.name,
        lastError = null,
        verifiedBackupJson = null,
        subjectId = subjectId,
        syllabusVersion = syllabusVersion,
        questionFingerprint = questionFingerprint,
        relevanceStatus = relevanceStatus.name,
        validationNote = validationNote
    )

    private fun StudyPlanTaskEntity.toDomain() = StudyPlanTask(
        id = id,
        title = title,
        subjectId = subjectId,
        subjectName = subjectName,
        questionId = questionId,
        planPeriod = runCatching { StudyPlanPeriod.valueOf(planPeriod) }.getOrDefault(StudyPlanPeriod.DAILY),
        scheduledDateEpochDay = scheduledDateEpochDay,
        targetMinutes = targetMinutes,
        isCompleted = isCompleted,
        reminderEnabled = reminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        notes = notes,
        createdAtEpochMs = createdAtEpochMs,
        completedAtEpochMs = completedAtEpochMs
    )

    private fun FlashcardEntity.toDomain() = FlashcardItem(
        id = id,
        questionId = questionId,
        subjectId = subjectId,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        frontPrompt = frontPrompt,
        backAnswer = backAnswer,
        diagramSpec = diagramJson?.let { raw ->
            runCatching { json.decodeFromString(MedicalDiagramSpec.serializer(), raw) }.getOrNull()
        },
        isDifficult = isDifficult,
        repetitions = repetitions,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
        nextReviewAtEpochMs = nextReviewAtEpochMs,
        lastReviewedAtEpochMs = lastReviewedAtEpochMs,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun RevisionBookEntryRow.toDomain() = RevisionBookEntry(
        id = id,
        questionId = questionId,
        subjectId = subjectId,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        originalQuestion = originalQuestion,
        marks = marks,
        personalNotes = personalNotes,
        savedAtEpochMs = savedAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        starCount = starCount,
        originalStarMark = originalStarMark,
        isBookmarked = isBookmarked,
        hasCachedNote = hasCachedNote,
        hasDiagrams = hasDiagrams
    )

    private fun PracticalVivaStationEntity.toDomain() = PracticalVivaStation(
        id = id,
        subjectId = subjectId,
        subjectName = subjectName,
        category = runCatching { VivaStationCategory.valueOf(category) }.getOrDefault(VivaStationCategory.VIVA_VOCE),
        title = title,
        scenarioSummary = scenarioSummary,
        identificationClues = runCatching {
            json.decodeFromString(ListSerializer(String.serializer()), identificationCluesJson)
        }.getOrDefault(emptyList()),
        questions = runCatching {
            json.decodeFromString(ListSerializer(VivaQuestionItem.serializer()), questionsJson)
        }.getOrDefault(emptyList()),
        linkedDiagram = diagramJson?.let { raw ->
            runCatching { json.decodeFromString(MedicalDiagramSpec.serializer(), raw) }.getOrNull()
        },
        isMastered = isMastered,
        isCustomOrAi = isCustomOrAi,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun PracticalVivaStation.toEntity() = PracticalVivaStationEntity(
        id = id,
        subjectId = subjectId,
        subjectName = subjectName,
        category = category.name,
        title = title,
        scenarioSummary = scenarioSummary,
        identificationCluesJson = json.encodeToString(ListSerializer(String.serializer()), identificationClues),
        questionsJson = json.encodeToString(ListSerializer(VivaQuestionItem.serializer()), questions),
        diagramJson = linkedDiagram?.let { json.encodeToString(MedicalDiagramSpec.serializer(), it) },
        isMastered = isMastered,
        isCustomOrAi = isCustomOrAi,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun TimedExamAttemptEntity.toDomain() = TimedExamAttempt(
        id = id,
        title = title,
        subjectId = subjectId,
        subjectName = subjectName,
        totalMarks = totalMarks,
        durationMinutes = durationMinutes,
        scoredMarks = scoredMarks,
        completedAtEpochMs = completedAtEpochMs,
        items = runCatching {
            json.decodeFromString(ListSerializer(TimedExamQuestionProgress.serializer()), itemsJson)
        }.getOrDefault(emptyList())
    )

    private fun decodeDiagrams(rawJson: String): List<MedicalDiagramSpec> {
        return runCatching {
            json.decodeFromString(ListSerializer(MedicalDiagramSpec.serializer()), rawJson)
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_CUSTOM_IMPORT_BYTES = 2 * 1024 * 1024

        fun resolveInstantSmartNoteCore(
            question: QuestionItem,
            subjectName: String,
            chapterTitle: String,
            marksOption: ExamMarksOption,
            cachedDbNotes: List<SmartExamNote>,
            inbuiltNoteProvider: InbuiltSmartNoteProvider
        ): Pair<SmartExamNote, Boolean> {
            val spec = com.example.data.notes.QuestionContentValidator.parseQuestion(question)
            var rejectedReason: String? = null

            fun isTrustedCachedNote(candidate: SmartExamNote): Boolean {
                if (candidate.questionId != question.id) return false
                if (candidate.generationStatus != NoteGenerationStatus.READY_COMPLETE) return false
                if (candidate.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.OFFLINE_BLUEPRINT) {
                    return false
                }
                if (candidate.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.NEEDS_REGENERATION ||
                    candidate.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.FLAGGED_MANUAL_REVIEW ||
                    candidate.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.UNIDENTIFIED_QUESTION
                ) {
                    rejectedReason = candidate.validationNote ?: candidate.lastError
                    return false
                }
                val validation = com.example.data.notes.QuestionContentValidator.validateNoteAgainstQuestion(question, candidate)
                if (!validation.isValid) {
                    rejectedReason = validation.diagnosticSummary
                    return false
                }
                return true
            }

            val exactReady = cachedDbNotes.firstOrNull {
                it.marks == marksOption.marks && isTrustedCachedNote(it)
            }
            if (exactReady != null) {
                return exactReady to true
            }

            val anyReady = cachedDbNotes
                .filter(::isTrustedCachedNote)
                .sortedByDescending { it.marks }
                .firstOrNull()
            if (anyReady != null) {
                val scaled = inbuiltNoteProvider.adaptNoteToMarks(
                    note = anyReady,
                    marksOption = marksOption,
                    minRequiredSections = spec.subparts.size
                ).copy(
                    isVerified = anyReady.isVerified,
                    contentVersion = anyReady.contentVersion,
                    hasVerifiedBackup = anyReady.hasVerifiedBackup,
                    generatedAtEpochMs = anyReady.generatedAtEpochMs,
                    subjectId = anyReady.subjectId.ifBlank { question.subjectId },
                    syllabusVersion = anyReady.syllabusVersion,
                    questionFingerprint = anyReady.questionFingerprint.ifBlank { spec.questionFingerprint },
                    relevanceStatus = anyReady.relevanceStatus,
                    validationNote = anyReady.validationNote
                )
                return scaled to true
            }

            val inbuilt = inbuiltNoteProvider.buildInbuiltNote(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = marksOption
            )
            val flaggedInbuilt = if (rejectedReason != null && inbuilt.relevanceStatus != com.example.domain.model.NoteRelevanceStatus.VERIFIED) {
                inbuilt.copy(
                    relevanceStatus = com.example.domain.model.NoteRelevanceStatus.NEEDS_REGENERATION,
                    validationNote = "Blocked mismatched cached note ($rejectedReason). Showing clean subpart blueprint for this exact question — tap 'Generate Exact Answer with AI'."
                )
            } else {
                inbuilt
            }
            return flaggedInbuilt to false
        }
    }
}
