package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.importer.TmQuestionBankImporter
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterWithCountsRow
import com.example.data.local.LinkedQuestionRow
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsDatabase
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithLinkCountRow
import com.example.data.local.SmartExamNoteEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SubjectWithCountsRow
import com.example.data.local.TopicEntity
import com.example.data.notes.FirebaseNoteAiBackend
import com.example.data.notes.NoteAiBackend
import com.example.data.notes.NotePreparationManager
import com.example.data.notes.PreGeneratedNotesSeeder
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.domain.model.AcademicYear
import com.example.domain.model.AnswerStatus
import com.example.domain.model.BackgroundPrepProgress
import com.example.domain.model.Chapter
import com.example.domain.model.ComparisonTable
import com.example.domain.model.CoverageOverview
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.LinkedQuestionDetail
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.NotePrepQueueSummary
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionLinkType
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.SmartExamNote
import com.example.domain.model.StudentPreferences
import com.example.domain.model.Subject
import com.example.domain.model.SubjectCoverageStat
import com.example.domain.model.ThemeMode
import com.example.domain.model.TmImportBatch
import com.example.domain.model.Topic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    private val prepManager: NotePreparationManager = NotePreparationManager(dao, aiBackend)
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

    suspend fun ensureOfficialTmBanksImported() {
        if (officialImportAttempted) return
        importMutex.withLock {
            if (officialImportAttempted) return
            withContext(Dispatchers.IO) {
                MedAsDatabase.seedInitialSyllabus(dao)
                importer.importBundledOfficialBanks()
                notesSeeder.seedPreGeneratedNotesAndQueue()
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
                                "PDF exceeds the 15 MB limit. Please select a single chapter or topic PDF instead of a full book."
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
            dao.getSmartNoteSync(questionId, marks)
        } ?: return Result.failure(IllegalStateException("Generate the Smart Exam Note before rendering an illustration."))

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
            hasVerifiedBackup = !verifiedBackupJson.isNullOrBlank()
        )
    }

    private fun decodeDiagrams(rawJson: String): List<MedicalDiagramSpec> {
        return runCatching {
            json.decodeFromString(ListSerializer(MedicalDiagramSpec.serializer()), rawJson)
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_CUSTOM_IMPORT_BYTES = 2 * 1024 * 1024
    }
}
