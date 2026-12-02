package com.example

import com.example.data.ai.GeneratedDiagramDto
import com.example.data.ai.GeneratedSmartNotePayload
import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.importer.TmQuestionBankImporter
import com.example.data.local.AcademicYearEntity
import com.example.data.local.ChapterEntity
import com.example.data.local.ChapterWithCountsRow
import com.example.data.local.CoverageStatsRow
import com.example.data.local.FlashcardEntity
import com.example.data.local.LinkedQuestionRow
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsDatabase
import com.example.data.local.NotePrepQueueEntity
import com.example.data.local.NotePrepQueueSummaryRow
import com.example.data.local.PracticalVivaStationEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionLinkEntity
import com.example.data.local.QuestionWithLinkCountRow
import com.example.data.local.RevisionBookEntryEntity
import com.example.data.local.RevisionBookEntryRow
import com.example.data.local.SmartExamNoteEntity
import com.example.data.local.StudyPlanTaskEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SubjectWithCountsRow
import com.example.data.local.TimedExamAttemptEntity
import com.example.data.local.TmImportBatchEntity
import com.example.data.local.TopicEntity
import com.example.data.notes.NoteAiBackend
import com.example.data.notes.NotePreparationManager
import com.example.data.notes.NotePreparationPriority
import com.example.data.notes.PreGeneratedNotesSeeder
import com.example.domain.model.AnswerStatus
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.PrepPriorityTier
import com.example.domain.model.PrepQueueStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class Stage4InstantNotesTest {

    @Test
    fun `seed JSON references real verbatim TM questions across Ophthalmology ENT FMT and SPM`() {
        val assetRoot = listOf(
            File("app/src/main/assets"),
            File("src/main/assets")
        ).firstOrNull { it.exists() } ?: error("Unable to locate src/main/assets")

        val seedFile = File(assetRoot, PreGeneratedNotesSeeder.SEED_ASSET_PATH)
        assertTrue("instant_notes_seed.json must exist", seedFile.exists())

        val seeder = PreGeneratedNotesSeeder(context = null, dao = FakeMedAsDao())
        val seedBundle = seeder.parseSeedAssetJson(seedFile.readText())
        assertTrue("Seed should contain at least 10 notes", seedBundle.notes.size >= 10)
        assertTrue(
            "Seed should include both READY_COMPLETE and BASIC_PREPARED examples",
            seedBundle.notes.any { it.generationStatus == NoteGenerationStatus.READY_COMPLETE.name } &&
                seedBundle.notes.any { it.generationStatus == NoteGenerationStatus.BASIC_PREPARED.name }
        )

        val importer = TmQuestionBankImporter(context = null, dao = FakeMedAsDao())
        val officialQuestionsById = mutableMapOf<String, String>()
        TmQuestionBankImporter.OFFICIAL_ASSET_PATHS.forEach { relPath ->
            val dto = importer.parseTmBankJson(File(assetRoot, relPath).readText())
            var order = 0
            dto.chapters.forEach { ch ->
                ch.questions.forEach { q ->
                    order += 1
                    officialQuestionsById["${dto.batchId}_q_$order"] = q.text.trim()
                }
            }
        }

        seedBundle.notes.forEach { seeded ->
            val actualText = officialQuestionsById[seeded.questionId]
            assertNotNull("Seeded questionId ${seeded.questionId} must exist in TM assets", actualText)
            assertEquals(
                "Original question wording must match verbatim for ${seeded.questionId}",
                actualText,
                seeded.originalQuestion
            )
            assertTrue(
                "Every seeded note including BASIC_PREPARED (${seeded.questionId}) must provide at least one labelled diagram",
                seeded.diagrams.isNotEmpty()
            )
            assertTrue(
                "Diagram nodes must be populated for ${seeded.questionId}",
                seeded.diagrams.all { it.nodes.size >= 2 }
            )
        }
    }

    @Test
    fun `database defines non-destructive migration 3_4`() {
        assertEquals(3, MedAsDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, MedAsDatabase.MIGRATION_3_4.endVersion)
    }

    @Test
    fun `scenarios A B C - cached complete note opens offline with zero unnecessary AI calls`() = runBlocking {
        val dao = FakeMedAsDao()
        val q = sampleQuestionEntity(id = "tm_ophth_1e_q_25", starCount = 5)
        dao.questions[q.id] = q
        dao.smartNotes["${q.id}_10"] = SmartExamNoteEntity(
            id = "${q.id}_10",
            questionId = q.id,
            marks = 10,
            level1Understand = "Simple offline trachoma summary.",
            level2Learn = "Detailed medical mechanism.",
            sectionsJson = """[{"heading":"Definition","summary":"Chlamydial keratoconjunctivitis","bulletPoints":["Serotypes A-C"],"keyTerms":["FISTO"]}]""",
            comparisonTablesJson = "[]",
            flowchartJson = null,
            diagramsJson = "[]",
            vivaPearlsJson = "[]",
            isVerified = true,
            generatedAtEpochMs = 1000L,
            originalQuestion = q.originalText,
            subjectName = "Ophthalmology",
            chapterTitle = "Diseases of Conjunctiva",
            contentVersion = 1,
            generationStatus = NoteGenerationStatus.READY_COMPLETE.name
        )

        val aiCalls = AtomicInteger(0)
        val offlineAi = FakeNoteAiBackend(aiCalls) { Result.failure(IllegalStateException("Offline")) }
        val manager = NotePreparationManager(dao, offlineAi)

        // Scenario C: auto-completion trigger does NOTHING on verified complete note
        manager.requestBackgroundCompletionIfNeeded(
            question = q.toItem(),
            subjectName = "Ophthalmology",
            chapterTitle = "Diseases of Conjunctiva",
            marksOption = ExamMarksOption.TEN
        )
        delay(80)
        assertEquals(0, aiCalls.get())

        // Non-explicit call returns existing note immediately with 0 AI calls even offline
        val res = manager.generateOrUpdateNote(
            question = q.toItem(),
            subjectName = "Ophthalmology",
            chapterTitle = "Diseases of Conjunctiva",
            marksOption = ExamMarksOption.TEN,
            isExplicitUpdate = false
        )
        assertTrue(res.isSuccess)
        assertEquals(0, aiCalls.get())
        assertEquals("Simple offline trachoma summary.", res.getOrThrow().level1Understand)
    }

    @Test
    fun `scenario D - incomplete BASIC_PREPARED note displays immediately and completes via background AI`() = runBlocking {
        val dao = FakeMedAsDao()
        val q = sampleQuestionEntity(id = "tm_ophth_1e_q_24", starCount = 5)
        dao.questions[q.id] = q
        dao.smartNotes["${q.id}_10"] = SmartExamNoteEntity(
            id = "${q.id}_10",
            questionId = q.id,
            marks = 10,
            level1Understand = "Basic offline overview of Ophthalmia Neonatorum.",
            level2Learn = "Basic mechanism.",
            sectionsJson = """[{"heading":"Definition","summary":"Day 1-28 neonatal conjunctivitis","bulletPoints":["Gonococcal & Chlamydial"],"keyTerms":["28 days"]}]""",
            comparisonTablesJson = "[]",
            flowchartJson = null,
            diagramsJson = "[]",
            vivaPearlsJson = "[]",
            isVerified = false,
            generatedAtEpochMs = 1000L,
            originalQuestion = q.originalText,
            subjectName = "Ophthalmology",
            chapterTitle = "Diseases of Conjunctiva",
            contentVersion = 1,
            generationStatus = NoteGenerationStatus.BASIC_PREPARED.name
        )

        val aiCalls = AtomicInteger(0)
        val ai = FakeNoteAiBackend(aiCalls) {
            delay(30)
            Result.success(validPayload("Completed AI explanation for Ophthalmia Neonatorum."))
        }
        val manager = NotePreparationManager(dao, ai)

        manager.requestBackgroundCompletionIfNeeded(
            question = q.toItem(),
            subjectName = "Ophthalmology",
            chapterTitle = "Diseases of Conjunctiva",
            marksOption = ExamMarksOption.TEN
        )
        delay(150)

        assertEquals(1, aiCalls.get())
        val saved = dao.getSmartNoteSync(q.id, 10)
        assertNotNull(saved)
        assertEquals(NoteGenerationStatus.READY_COMPLETE.name, saved!!.generationStatus)
        assertEquals("Completed AI explanation for Ophthalmia Neonatorum.", saved.level1Understand)
        assertTrue(saved.isVerified)
    }

    @Test
    fun `scenario E & F - explicit update preserves verified backup on failure and supports restore on success`() = runBlocking {
        val dao = FakeMedAsDao()
        val q = sampleQuestionEntity(id = "tm_fmt_1e_q_1", starCount = 5)
        dao.questions[q.id] = q

        // Scenario E: missing note does NOT auto-trigger AI
        val aiCalls = AtomicInteger(0)
        var shouldFail = false
        val ai = FakeNoteAiBackend(aiCalls) {
            if (shouldFail) {
                Result.failure(IllegalStateException("Network unavailable"))
            } else {
                Result.success(validPayload("Updated Inquest v${aiCalls.get()}"))
            }
        }
        val manager = NotePreparationManager(dao, ai)
        manager.requestBackgroundCompletionIfNeeded(q.toItem(), "FMT", "Legal Procedures", ExamMarksOption.TEN)
        delay(60)
        assertEquals(0, aiCalls.get())

        // Explicit generate v1
        val v1 = manager.generateOrUpdateNote(q.toItem(), "FMT", "Legal Procedures", ExamMarksOption.TEN, isExplicitUpdate = false)
        assertTrue(v1.isSuccess)
        assertEquals(1, v1.getOrThrow().contentVersion)

        // Scenario F1: Explicit update fails -> v1 verified content remains untouched
        shouldFail = true
        val failedUpdate = manager.generateOrUpdateNote(q.toItem(), "FMT", "Legal Procedures", ExamMarksOption.TEN, isExplicitUpdate = true)
        assertTrue(failedUpdate.isFailure)
        val afterFail = dao.getSmartNoteSync(q.id, 10)!!
        assertEquals(1, afterFail.contentVersion)
        assertTrue(afterFail.level1Understand.contains("Updated Inquest v1"))
        assertEquals("Network unavailable", afterFail.lastError)

        // Scenario F2: Explicit update succeeds -> increments to v2 and saves v1 backup for restore
        shouldFail = false
        val v2 = manager.generateOrUpdateNote(q.toItem(), "FMT", "Legal Procedures", ExamMarksOption.TEN, isExplicitUpdate = true)
        assertTrue(v2.isSuccess)
        assertEquals(2, v2.getOrThrow().contentVersion)
        assertTrue(v2.getOrThrow().hasVerifiedBackup)

        val restored = manager.restorePreviousVerifiedNote(q.id, 10)
        assertTrue(restored.isSuccess)
        assertEquals(1, restored.getOrThrow().contentVersion)
        assertTrue(restored.getOrThrow().level1Understand.contains("Updated Inquest v1"))
    }

    @Test
    fun `scenario G & H - priority queue orders ASRAM then HighYield then OtherTM then Additional, supports retry & deduplicates concurrent calls`() = runBlocking {
        val dao = FakeMedAsDao()
        val qAdd = sampleQuestionEntity(id = "add_1", sourceType = QuestionSourceType.ADDITIONAL_SYLLABUS.name, starCount = 0)
        val qOther = sampleQuestionEntity(id = "tm_other", sourceType = QuestionSourceType.TM_ORIGINAL.name, starCount = 3)
        val qHigh = sampleQuestionEntity(id = "tm_high", sourceType = QuestionSourceType.TM_ORIGINAL.name, starCount = 5)
        val qAsram = sampleQuestionEntity(id = "tm_asram", sourceType = QuestionSourceType.TM_ORIGINAL.name, starCount = 1, isAsram = true)
        listOf(qAdd, qOther, qHigh, qAsram).forEach { q ->
            dao.questions[q.id] = q
            val (tier, score) = NotePreparationPriority.classify(q)
            dao.queue["queue_${q.id}_5"] = NotePrepQueueEntity(
                id = "queue_${q.id}_5",
                questionId = q.id,
                marks = 5,
                priorityTier = tier.rank,
                priorityScore = score,
                status = PrepQueueStatus.QUEUED.name,
                updatedAtEpochMs = 1L
            )
        }

        // Verify tier classification ranks
        assertEquals(PrepPriorityTier.ASRAM_FIRST_INTERNAL, NotePreparationPriority.classify(qAsram).first)
        assertEquals(PrepPriorityTier.HIGH_YIELD_TM, NotePreparationPriority.classify(qHigh).first)
        assertEquals(PrepPriorityTier.OTHER_TM, NotePreparationPriority.classify(qOther).first)
        assertEquals(PrepPriorityTier.ADDITIONAL_SYLLABUS, NotePreparationPriority.classify(qAdd).first)

        val generatedOrder = mutableListOf<String>()
        var failTarget: String? = "tm_high"
        val aiCalls = AtomicInteger(0)
        val ai = FakeNoteAiBackend(aiCalls) { q ->
            delay(25)
            generatedOrder.add(q.id)
            if (q.id == failTarget) {
                Result.failure(IllegalStateException("Transient error"))
            } else {
                Result.success(validPayload("Note for ${q.id}"))
            }
        }
        val manager = NotePreparationManager(dao, ai)

        // Batch of 2 must execute ASRAM first, then HIGH_YIELD (which fails cleanly)
        val batch1 = manager.runNextBatch(batchSize = 2)
        assertTrue(batch1.isSuccess)
        assertEquals(listOf("tm_asram", "tm_high"), generatedOrder)
        assertEquals(PrepQueueStatus.COMPLETED.name, dao.queue["queue_tm_asram_5"]!!.status)
        assertEquals(PrepQueueStatus.FAILED.name, dao.queue["queue_tm_high_5"]!!.status)

        // Retry failed -> tm_high returns to QUEUED ahead of qOther & qAdd
        failTarget = null
        manager.retryFailedQueueItems()
        val batch2 = manager.runNextBatch(batchSize = 2)
        assertEquals(2, batch2.getOrNull())
        assertEquals(listOf("tm_asram", "tm_high", "tm_high", "tm_other"), generatedOrder)

        // Scenario H: Concurrent calls for the same (questionId, marks) deduplicate to 1 AI call
        val countBefore = aiCalls.get()
        val results = listOf(
            async { manager.generateOrUpdateNote(qAdd.toItem(), "Ophth", "Ch1", ExamMarksOption.FIVE, isExplicitUpdate = false) },
            async { manager.generateOrUpdateNote(qAdd.toItem(), "Ophth", "Ch1", ExamMarksOption.FIVE, isExplicitUpdate = false) }
        ).awaitAll()
        assertEquals(countBefore + 1, aiCalls.get())
        assertTrue(results.any { it.isSuccess })
    }

    @Test
    fun `MBBS university exam prompt and PDF synthesis enforce model headings, Draw-in-Exam diagrams, and PDF size validation`() = runBlocking {
        val q = sampleQuestionEntity(id = "tm_ent_1e_q_1", starCount = 5).toItem()
        val pdfPrompt = SmartExamNoteGenerator.buildPdfStudyNotePrompt(
            question = q,
            subjectName = "Otorhinolaryngology (ENT)",
            chapterTitle = "Diseases of Ear",
            marksOption = ExamMarksOption.TEN
        )
        assertTrue(pdfPrompt.contains("MBBS university examiner"))
        assertTrue(pdfPrompt.contains("Draw in Exam:"))
        assertTrue(pdfPrompt.contains("NEVER copy copyrighted sentences"))
        assertTrue(pdfPrompt.contains("COMPULSORY Labelled Diagrams"))

        val dao = FakeMedAsDao()
        dao.questions["tm_ent_1e_q_1"] = sampleQuestionEntity(id = "tm_ent_1e_q_1", starCount = 5)
        val aiCalls = AtomicInteger(0)
        val ai = FakeNoteAiBackend(
            calls = aiCalls,
            pdfResponder = { _, bytes ->
                Result.success(validPayload("PDF-Synthesized University Model (${bytes.size} bytes)"))
            },
            responder = { Result.success(validPayload("Standard AI Note")) }
        )
        val manager = NotePreparationManager(dao, ai)

        // Empty PDF rejected without calling AI
        val emptyRes = manager.generateOrUpdateNoteFromPdf(q, "ENT", "Ear", ExamMarksOption.TEN, ByteArray(0))
        assertTrue(emptyRes.isFailure)
        assertEquals(0, aiCalls.get())

        // Oversized PDF (> 15 MB) rejected without calling AI
        val oversized = ByteArray(SmartExamNoteGenerator.MAX_PDF_BYTES + 1)
        val oversizedRes = manager.generateOrUpdateNoteFromPdf(q, "ENT", "Ear", ExamMarksOption.TEN, oversized)
        assertTrue(oversizedRes.isFailure)
        assertEquals(0, aiCalls.get())

        // First generate baseline verified note v1
        val v1 = manager.generateOrUpdateNote(q, "ENT", "Ear", ExamMarksOption.TEN, isExplicitUpdate = false)
        assertTrue(v1.isSuccess)
        assertEquals(1, v1.getOrThrow().contentVersion)

        // Valid PDF synthesizes v2 while preserving v1 verified backup
        val fakePdf = "%PDF-1.4\nSample study notes".toByteArray()
        val v2 = manager.generateOrUpdateNoteFromPdf(q, "ENT", "Ear", ExamMarksOption.TEN, fakePdf)
        assertTrue(v2.isSuccess)
        assertEquals(2, v2.getOrThrow().contentVersion)
        assertTrue(v2.getOrThrow().hasVerifiedBackup)
        assertTrue(v2.getOrThrow().level1Understand.contains("PDF-Synthesized University Model"))
    }

    private fun validPayload(summary: String) = GeneratedSmartNotePayload(
        level1Understand = summary,
        level2Learn = "$summary detailed",
        examSections = listOf(
            ExamNoteSection(
                heading = "Definition",
                summary = summary,
                bulletPoints = listOf("Point 1", "Point 2"),
                keyTerms = listOf("KeyTerm")
            )
        ),
        diagrams = listOf(
            GeneratedDiagramDto(
                title = "Sample Diagram",
                category = "Anatomy",
                caption = "Caption",
                diagramType = "ANATOMY_LAYERS"
            )
        ),
        vivaPearls = listOf("Viva pearl 1")
    )

    private fun sampleQuestionEntity(
        id: String,
        sourceType: String = QuestionSourceType.TM_ORIGINAL.name,
        starCount: Int = 5,
        isAsram: Boolean = false
    ) = QuestionEntity(
        id = id,
        subjectId = "subj_ophth",
        chapterId = "ch_1",
        topicId = null,
        importBatchId = "tm_ophth_1e",
        sourceType = sourceType,
        originalText = "Sample MBBS exam question $id",
        normalizedKey = "sample mbbs exam question $id",
        questionType = QuestionFormatType.LAQ.name,
        starCount = starCount,
        originalStarMark = "*".repeat(starCount),
        importanceLabel = "Most Repeated",
        marksHint = "10M",
        remarks = null,
        categoryTags = "LAQ",
        sourcePage = 1,
        orderIndex = 1,
        answerStatus = AnswerStatus.PENDING.name,
        isBookmarked = false,
        isAsramFirstInternal = isAsram
    )

    private fun QuestionEntity.toItem() = QuestionItem(
        id = id,
        subjectId = subjectId,
        chapterId = chapterId,
        sourceType = QuestionSourceType.valueOf(sourceType),
        originalText = originalText,
        questionType = QuestionFormatType.valueOf(questionType),
        starCount = starCount,
        originalStarMark = originalStarMark,
        importanceLabel = importanceLabel,
        marksHint = marksHint,
        isAsramFirstInternal = isAsramFirstInternal
    )

    private class FakeNoteAiBackend(
        private val calls: AtomicInteger,
        private val pdfResponder: (suspend (QuestionItem, ByteArray) -> Result<GeneratedSmartNotePayload>)? = null,
        private val responder: suspend (QuestionItem) -> Result<GeneratedSmartNotePayload>
    ) : NoteAiBackend {
        override suspend fun generateNote(
            question: QuestionItem,
            subjectName: String,
            chapterTitle: String,
            marksOption: ExamMarksOption
        ): Result<GeneratedSmartNotePayload> {
            calls.incrementAndGet()
            return responder(question)
        }

        override suspend fun generateNoteFromPdf(
            question: QuestionItem,
            subjectName: String,
            chapterTitle: String,
            marksOption: ExamMarksOption,
            pdfBytes: ByteArray
        ): Result<GeneratedSmartNotePayload> {
            calls.incrementAndGet()
            return pdfResponder?.invoke(question, pdfBytes) ?: responder(question)
        }

        override suspend fun generateDiagramImage(
            diagramSpec: MedicalDiagramSpec,
            questionText: String,
            subjectName: String
        ): Result<String> = Result.failure(UnsupportedOperationException("Not used"))
    }

    private class FakeMedAsDao : MedAsDao {
        val questions = linkedMapOf<String, QuestionEntity>()
        val smartNotes = linkedMapOf<String, SmartExamNoteEntity>()
        val queue = linkedMapOf<String, NotePrepQueueEntity>()
        private val queueFlow = MutableStateFlow(NotePrepQueueSummaryRow(0, 0, 0, 0, 0, 0, 0, 0, 0))

        override fun observeAcademicYears(): Flow<List<AcademicYearEntity>> = flowOf(emptyList())
        override fun observeAcademicYearById(yearId: String): Flow<AcademicYearEntity?> = flowOf(null)
        override fun observeSubjectsByYear(yearId: String): Flow<List<SubjectWithCountsRow>> = flowOf(emptyList())
        override fun observeSubjectById(subjectId: String): Flow<SubjectWithCountsRow?> = flowOf(null)
        override fun observeChaptersBySubject(subjectId: String): Flow<List<ChapterWithCountsRow>> = flowOf(emptyList())
        override fun observeChapterById(chapterId: String): Flow<ChapterWithCountsRow?> = flowOf(null)
        override fun observeTopicsByChapter(chapterId: String): Flow<List<TopicEntity>> = flowOf(emptyList())
        override fun observeQuestionsByChapter(chapterId: String): Flow<List<QuestionWithLinkCountRow>> = flowOf(emptyList())
        override fun observeQuestionsBySubject(subjectId: String): Flow<List<QuestionWithLinkCountRow>> = flowOf(emptyList())
        override fun observeAllQuestions(): Flow<List<QuestionWithLinkCountRow>> = flowOf(emptyList())
        override fun observeQuestionById(questionId: String): Flow<QuestionWithLinkCountRow?> = flowOf(null)
        override fun observeLinkedQuestions(questionId: String): Flow<List<LinkedQuestionRow>> = flowOf(emptyList())
        override fun observeImportBatches(): Flow<List<TmImportBatchEntity>> = flowOf(emptyList())
        override suspend fun getImportBatchById(batchId: String): TmImportBatchEntity? = null
        override fun observeCoverageStats(): Flow<CoverageStatsRow> = flowOf(CoverageStatsRow(0, 0, 0, 0, 0, 0, 0))
        override fun observeTotalLinkCount(): Flow<Int> = flowOf(0)
        override fun observeImportBatchCount(): Flow<Int> = flowOf(0)
        override fun observeTotalChapterCount(): Flow<Int> = flowOf(0)
        override fun observeTotalTopicCount(): Flow<Int> = flowOf(0)
        override fun observeTotalSubjectCount(): Flow<Int> = flowOf(0)
        override suspend fun countQuestionsByBatch(batchId: String): Int = 0
        override suspend fun getTotalLinkCountSync(): Int = 0
        override suspend fun getAllQuestionsSync(): List<QuestionEntity> = questions.values.toList()
        override suspend fun getQuestionsBySubjectSync(subjectId: String): List<QuestionEntity> =
            questions.values.filter { it.subjectId == subjectId }
        override suspend fun getChaptersBySubjectSync(subjectId: String): List<ChapterEntity> = emptyList()
        override suspend fun countSubjectsWithName(yearId: String, name: String): Int = 0
        override suspend fun countChaptersWithTitle(subjectId: String, title: String): Int = 0
        override suspend fun countTopicsWithTitle(chapterId: String, title: String): Int = 0
        override suspend fun maxSubjectOrder(yearId: String): Int = 0
        override suspend fun maxChapterOrder(subjectId: String): Int = 0
        override suspend fun maxTopicOrder(chapterId: String): Int = 0
        override suspend fun maxQuestionOrder(chapterId: String): Int = 0
        override suspend fun insertAcademicYearsIgnore(years: List<AcademicYearEntity>) {}
        override suspend fun insertSubjectsIgnore(subjects: List<SubjectEntity>) {}
        override suspend fun insertChaptersIgnore(chapters: List<ChapterEntity>) {}
        override suspend fun insertQuestionsIgnore(questions: List<QuestionEntity>) {
            questions.forEach { this.questions.putIfAbsent(it.id, it) }
        }
        override suspend fun insertQuestionLinksIgnore(links: List<QuestionLinkEntity>) {}
        override suspend fun insertImportBatchIgnore(batch: TmImportBatchEntity) {}
        override suspend fun insertSubject(subject: SubjectEntity) {}
        override suspend fun insertChapter(chapter: ChapterEntity) {}
        override suspend fun insertTopic(topic: TopicEntity) {}
        override suspend fun insertQuestion(question: QuestionEntity) {
            questions[question.id] = question
        }
        override suspend fun updateQuestionAnswerStatus(questionId: String, status: String) {
            questions[questionId]?.let { questions[questionId] = it.copy(answerStatus = status) }
        }
        override suspend fun updateQuestionBookmark(questionId: String, isBookmarked: Boolean) {
            questions[questionId]?.let { questions[questionId] = it.copy(isBookmarked = isBookmarked) }
        }
        override suspend fun updateQuestionAsramTag(questionId: String, isAsram: Boolean) {
            questions[questionId]?.let { questions[questionId] = it.copy(isAsramFirstInternal = isAsram) }
        }
        override suspend fun getQuestionByIdSync(questionId: String): QuestionEntity? = questions[questionId]
        override suspend fun getSubjectByIdSync(subjectId: String): SubjectEntity? = null
        override suspend fun getChapterByIdSync(chapterId: String): ChapterEntity? = null
        override suspend fun deleteCustomChapter(chapterId: String) {}
        override suspend fun deleteTopic(topicId: String) {}
        override fun observeSmartNotesForQuestion(questionId: String): Flow<List<SmartExamNoteEntity>> =
            flowOf(smartNotes.values.filter { it.questionId == questionId })
        override fun observeSmartNote(questionId: String, marks: Int): Flow<SmartExamNoteEntity?> =
            flowOf(smartNotes["${questionId}_$marks"])
        override suspend fun getSmartNoteSync(questionId: String, marks: Int): SmartExamNoteEntity? =
            smartNotes["${questionId}_$marks"]
        override suspend fun getReadySmartNoteKeysSync(): List<String> =
            smartNotes.values.filter { it.generationStatus == NoteGenerationStatus.READY_COMPLETE.name }
                .map { "${it.questionId}_${it.marks}" }
        override suspend fun upsertSmartNote(note: SmartExamNoteEntity) {
            smartNotes["${note.questionId}_${note.marks}"] = note
        }
        override suspend fun insertSmartNotesIgnore(notes: List<SmartExamNoteEntity>) {
            notes.forEach { smartNotes.putIfAbsent("${it.questionId}_${it.marks}", it) }
        }
        override suspend fun updateSmartNoteDiagrams(noteId: String, diagramsJson: String) {}
        override suspend fun updateSmartNoteVerified(noteId: String, isVerified: Boolean) {}
        override fun observeQueueSummary(): Flow<NotePrepQueueSummaryRow> = queueFlow.map { it }
        override suspend fun getNextQueuedBatch(limit: Int): List<NotePrepQueueEntity> =
            queue.values
                .filter { it.status == PrepQueueStatus.QUEUED.name }
                .sortedWith(
                    compareBy<NotePrepQueueEntity> { it.priorityTier }
                        .thenByDescending { it.priorityScore }
                        .thenBy { it.updatedAtEpochMs }
                )
                .take(limit)
        override suspend fun getQueueItemSync(questionId: String, marks: Int): NotePrepQueueEntity? =
            queue.values.firstOrNull { it.questionId == questionId && it.marks == marks }
        override suspend fun insertQueueItemsIgnore(items: List<NotePrepQueueEntity>) {
            items.forEach { queue.putIfAbsent(it.id, it) }
        }
        override suspend fun upsertQueueItem(item: NotePrepQueueEntity) {
            queue[item.id] = item
        }
        override suspend fun updateQueueItemStatus(
            id: String,
            status: String,
            attemptCount: Int,
            lastError: String?,
            updatedAtEpochMs: Long
        ) {
            queue[id]?.let {
                queue[id] = it.copy(
                    status = status,
                    attemptCount = attemptCount,
                    lastError = lastError,
                    updatedAtEpochMs = updatedAtEpochMs
                )
            }
        }
        override suspend fun updateQueuePriorityForQuestion(
            questionId: String,
            priorityTier: Int,
            priorityScore: Int,
            updatedAtEpochMs: Long
        ) {
            queue.values.filter { it.questionId == questionId }.forEach {
                queue[it.id] = it.copy(
                    priorityTier = priorityTier,
                    priorityScore = priorityScore,
                    updatedAtEpochMs = updatedAtEpochMs
                )
            }
        }
        override suspend fun markQueueCompletedIfExists(questionId: String, marks: Int, updatedAtEpochMs: Long) {
            queue.values.firstOrNull { it.questionId == questionId && it.marks == marks }?.let {
                queue[it.id] = it.copy(status = PrepQueueStatus.COMPLETED.name, lastError = null, updatedAtEpochMs = updatedAtEpochMs)
            }
        }
        override suspend fun resetFailedQueueItems(updatedAtEpochMs: Long) {
            queue.values.filter { it.status == PrepQueueStatus.FAILED.name }.forEach {
                queue[it.id] = it.copy(status = PrepQueueStatus.QUEUED.name, updatedAtEpochMs = updatedAtEpochMs)
            }
        }
        override suspend fun resetStuckInProgressQueueItems(updatedAtEpochMs: Long) {
            queue.values.filter { it.status == PrepQueueStatus.IN_PROGRESS.name }.forEach {
                queue[it.id] = it.copy(status = PrepQueueStatus.QUEUED.name, updatedAtEpochMs = updatedAtEpochMs)
            }
        }

        private val studyPlanTasks = linkedMapOf<String, StudyPlanTaskEntity>()
        private val flashcards = linkedMapOf<String, FlashcardEntity>()
        private val revisionEntries = linkedMapOf<String, RevisionBookEntryEntity>()

        override fun observeStudyPlanTasks(): Flow<List<StudyPlanTaskEntity>> = flowOf(studyPlanTasks.values.toList())
        override suspend fun getAllStudyPlanTasksSync(): List<StudyPlanTaskEntity> = studyPlanTasks.values.toList()
        override suspend fun upsertStudyPlanTask(task: StudyPlanTaskEntity) {
            studyPlanTasks[task.id] = task
        }
        override suspend fun insertStudyPlanTasksIgnore(tasks: List<StudyPlanTaskEntity>) {
            tasks.forEach { studyPlanTasks.putIfAbsent(it.id, it) }
        }
        override suspend fun updateStudyPlanTaskCompleted(taskId: String, isCompleted: Boolean, completedAtEpochMs: Long?) {
            studyPlanTasks[taskId]?.let { studyPlanTasks[taskId] = it.copy(isCompleted = isCompleted, completedAtEpochMs = completedAtEpochMs) }
        }
        override suspend fun deleteStudyPlanTask(taskId: String) {
            studyPlanTasks.remove(taskId)
        }
        override fun observeFlashcards(): Flow<List<FlashcardEntity>> = flowOf(flashcards.values.toList())
        override suspend fun getAllFlashcardsSync(): List<FlashcardEntity> = flashcards.values.toList()
        override suspend fun getFlashcardByIdSync(cardId: String): FlashcardEntity? = flashcards[cardId]
        override suspend fun getFlashcardByQuestionIdSync(questionId: String): FlashcardEntity? =
            flashcards.values.firstOrNull { it.questionId == questionId }
        override suspend fun upsertFlashcard(card: FlashcardEntity) {
            flashcards[card.id] = card
        }
        override suspend fun insertFlashcardsIgnore(cards: List<FlashcardEntity>) {
            cards.forEach { flashcards.putIfAbsent(it.id, it) }
        }
        override suspend fun updateFlashcardDifficult(cardId: String, isDifficult: Boolean) {
            flashcards[cardId]?.let { flashcards[cardId] = it.copy(isDifficult = isDifficult) }
        }
        override suspend fun deleteFlashcard(cardId: String) {
            flashcards.remove(cardId)
        }
        override fun observeRevisionBookEntries(): Flow<List<RevisionBookEntryRow>> = flowOf(emptyList())
        override suspend fun getAllRevisionBookEntriesSync(): List<RevisionBookEntryEntity> = revisionEntries.values.toList()
        override suspend fun getRevisionBookEntryByQuestionIdSync(questionId: String): RevisionBookEntryEntity? =
            revisionEntries.values.firstOrNull { it.questionId == questionId }
        override fun observeIsInRevisionBook(questionId: String): Flow<Boolean> =
            flowOf(revisionEntries.values.any { it.questionId == questionId })
        override suspend fun upsertRevisionBookEntry(entry: RevisionBookEntryEntity) {
            revisionEntries[entry.id] = entry
        }
        override suspend fun insertRevisionBookEntriesIgnore(entries: List<RevisionBookEntryEntity>) {
            entries.forEach { revisionEntries.putIfAbsent(it.id, it) }
        }
        override suspend fun updateRevisionPersonalNotes(questionId: String, notes: String, updatedAtEpochMs: Long) {
            revisionEntries.values.firstOrNull { it.questionId == questionId }?.let {
                revisionEntries[it.id] = it.copy(personalNotes = notes, updatedAtEpochMs = updatedAtEpochMs)
            }
        }
        override suspend fun deleteRevisionBookEntryByQuestionId(questionId: String) {
            val target = revisionEntries.values.firstOrNull { it.questionId == questionId } ?: return
            revisionEntries.remove(target.id)
        }
        override suspend fun getAllSmartNotesSync(): List<SmartExamNoteEntity> = smartNotes.values.toList()
        override suspend fun getAllChaptersSync(): List<ChapterEntity> = emptyList()
        override suspend fun getAllTopicsSync(): List<TopicEntity> = emptyList()

        private val vivaStations = linkedMapOf<String, PracticalVivaStationEntity>()
        private val examAttempts = linkedMapOf<String, TimedExamAttemptEntity>()

        override fun observePracticalVivaStations(): Flow<List<PracticalVivaStationEntity>> =
            flowOf(vivaStations.values.toList())
        override suspend fun getAllPracticalVivaStationsSync(): List<PracticalVivaStationEntity> =
            vivaStations.values.toList()
        override suspend fun countPracticalVivaStationsSync(): Int = vivaStations.size
        override suspend fun insertPracticalVivaStationsIgnore(stations: List<PracticalVivaStationEntity>) {
            stations.forEach { vivaStations.putIfAbsent(it.id, it) }
        }
        override suspend fun upsertPracticalVivaStation(station: PracticalVivaStationEntity) {
            vivaStations[station.id] = station
        }
        override suspend fun updatePracticalVivaMastered(stationId: String, isMastered: Boolean) {
            vivaStations[stationId]?.let { vivaStations[stationId] = it.copy(isMastered = isMastered) }
        }
        override fun observeTimedExamAttempts(): Flow<List<TimedExamAttemptEntity>> =
            flowOf(examAttempts.values.toList())
        override suspend fun getAllTimedExamAttemptsSync(): List<TimedExamAttemptEntity> =
            examAttempts.values.toList()
        override suspend fun insertTimedExamAttempt(attempt: TimedExamAttemptEntity) {
            examAttempts[attempt.id] = attempt
        }
        override suspend fun insertTimedExamAttemptsIgnore(attempts: List<TimedExamAttemptEntity>) {
            attempts.forEach { examAttempts.putIfAbsent(it.id, it) }
        }
    }
}
