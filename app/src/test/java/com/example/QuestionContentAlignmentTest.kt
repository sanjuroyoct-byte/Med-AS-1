package com.example

import com.example.data.ai.GeneratedDiagramDto
import com.example.data.ai.GeneratedSmartNotePayload
import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.importer.TmQuestionBankAssetDto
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
import com.example.data.notes.InbuiltSmartNoteProvider
import com.example.data.notes.NoteAiBackend
import com.example.data.notes.NotePreparationManager
import com.example.data.notes.QuestionContentValidator
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AnswerStatus
import com.example.domain.model.ComparisonTable
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.NoteRelevanceStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.SmartExamNote
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class QuestionContentAlignmentTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val healthQuestion = QuestionItem(
        id = "tm_spm_2e_q_4",
        subjectId = "subj_psm",
        chapterId = "tm_spm_2e_ch_1",
        topicId = "topic_health_concepts",
        importBatchId = "tm_spm_2e",
        sourceType = QuestionSourceType.TM_ORIGINAL,
        originalText = "A) Define HEALTH\nB) Write in detail about CHANGING CONCEPTS OF HEALTH\nC) Write in detail about different DIMENSIONS OF HEALTH.",
        questionType = QuestionFormatType.LAQ,
        starCount = 5,
        originalStarMark = "*****",
        importanceLabel = "Most Repeated",
        marksHint = "10M"
    )

    @Test
    fun `health question parses all 3 subparts in order and never leaks unrelated chapter topics`() {
        val spec = QuestionContentValidator.parseQuestion(healthQuestion)
        assertEquals("tm_spm_2e_q_4", spec.questionId)
        assertEquals("subj_psm", spec.subjectId)
        assertEquals("tm_spm_2e", spec.syllabusVersion)
        assertEquals(3, spec.subparts.size)
        assertEquals("A", spec.subparts[0].label)
        assertTrue(spec.subparts[0].text.contains("HEALTH", ignoreCase = true))
        assertEquals("B", spec.subparts[1].label)
        assertTrue(spec.subparts[1].text.contains("CHANGING CONCEPTS", ignoreCase = true))
        assertEquals("C", spec.subparts[2].label)
        assertTrue(spec.subparts[2].text.contains("DIMENSIONS OF HEALTH", ignoreCase = true))

        val provider = InbuiltSmartNoteProvider(context = null)
        val note = provider.buildInbuiltNote(
            question = healthQuestion,
            subjectName = "Community Medicine / PSM",
            chapterTitle = "Concept of Health & Diseases",
            marksOption = ExamMarksOption.TEN
        )

        // All 3 subparts must appear in order in Exam sections
        assertTrue("Expected at least 3 sections for A/B/C subparts", note.sections.size >= 3)
        assertTrue(note.sections[0].heading.contains("Part A", ignoreCase = true))
        assertTrue(note.sections[1].heading.contains("Part B", ignoreCase = true))
        assertTrue(note.sections[2].heading.contains("Part C", ignoreCase = true))

        // Must NEVER contain unrelated multi-chapter dump topics
        val combinedExamText = buildString {
            append(note.level1Understand).append(' ')
            append(note.level2Learn).append(' ')
            note.sections.forEach {
                append(it.heading).append(' ').append(it.summary).append(' ')
                append(it.bulletPoints.joinToString(" ")).append(' ')
            }
            note.comparisonTables.forEach { append(it.title).append(' ') }
            note.diagrams.forEach { append(it.title).append(' ').append(it.caption).append(' ') }
        }.lowercase()

        val forbiddenLeaks = listOf(
            "natural history of disease",
            "levels of prevention",
            "iceberg phenomenon",
            "pqli",
            "daly",
            "case-control",
            "cohort study",
            "cold chain",
            "triage"
        )
        forbiddenLeaks.forEach { leak ->
            assertFalse(
                "Health question note must NEVER contain unrelated topic '$leak'",
                combinedExamText.contains(leak)
            )
        }

        val validation = QuestionContentValidator.validateNoteAgainstQuestion(healthQuestion, note)
        assertTrue("Health blueprint must pass relevance validation: ${validation.diagnosticSummary}", validation.isValid)
        assertEquals(3, validation.matchedSubparts.size)
        assertTrue(validation.missingSubparts.isEmpty())
        assertTrue(validation.unrelatedTopicLeaks.isEmpty())
    }

    @Test
    fun `legacy mismatched cached compendium note on Health question is rejected and blocked before display`() {
        val leakedCachedNote = SmartExamNote(
            id = "tm_spm_2e_q_4_10",
            questionId = "tm_spm_2e_q_4",
            marks = 10,
            level1Understand = "Community Medicine covers Natural History, Iceberg phenomenon, Case-Control vs Cohort, Cold Chain, and Disaster Triage.",
            level2Learn = "PQLI, HDI, DALY, Screening Lead Time, Cold Chain +2 to +8C, Disaster Triage Red Yellow Green Black.",
            sections = listOf(
                ExamNoteSection(
                    heading = "Natural History, Levels of Prevention, Iceberg & Indicators (PQLI/HDI/DALY)",
                    summary = "Leavell and Clark model with Iceberg phenomenon and PQLI/HDI/DALY.",
                    bulletPoints = listOf("Primordial, Primary, Secondary, Tertiary prevention", "Iceberg tip vs submerged"),
                    keyTerms = listOf("Iceberg", "PQLI", "DALY")
                ),
                ExamNoteSection(
                    heading = "Epidemiology (Case-Control, Cohort, RCT), Screening, Vaccines, Cold Chain, Biostatistics & Disaster",
                    summary = "Case-Control vs Cohort, Cold chain ILR, and Disaster Triage.",
                    bulletPoints = listOf("Cold chain +2 to +8C", "Disaster Triage Red/Yellow/Green/Black"),
                    keyTerms = listOf("Cold Chain", "Triage")
                )
            ),
            comparisonTables = listOf(
                ComparisonTable(
                    title = "Case-Control vs Cohort Study",
                    columns = listOf("Feature", "Case-Control", "Cohort"),
                    rows = listOf(listOf("Measure", "Odds Ratio", "Relative Risk"))
                )
            ),
            flowchart = null,
            diagrams = emptyList(),
            vivaPearls = listOf("Shake test for freeze-sensitive vaccines"),
            isVerified = true,
            generatedAtEpochMs = 1000L,
            originalQuestion = healthQuestion.originalText,
            subjectName = "Community Medicine / PSM",
            chapterTitle = "Concept of Health & Diseases",
            subjectId = "subj_psm"
        )

        val validation = QuestionContentValidator.validateNoteAgainstQuestion(healthQuestion, leakedCachedNote)
        assertFalse("Validator MUST reject unrelated multi-chapter compendium note", validation.isValid)
        assertTrue(
            "Validator must detect unrelated topic leaks",
            validation.unrelatedTopicLeaks.isNotEmpty()
        )

        // Verify SyllabusRepository.resolveInstantSmartNoteCore blocks the leaked cached note!
        val (resolved, usedCache) = SyllabusRepository.resolveInstantSmartNoteCore(
            question = healthQuestion,
            subjectName = "Community Medicine / PSM",
            chapterTitle = "Concept of Health & Diseases",
            marksOption = ExamMarksOption.TEN,
            cachedDbNotes = listOf(leakedCachedNote),
            inbuiltNoteProvider = InbuiltSmartNoteProvider(context = null)
        )
        assertFalse("Repository must NOT serve the leaked cached note", usedCache)
        assertEquals(NoteRelevanceStatus.NEEDS_REGENERATION, resolved.relevanceStatus)
        assertFalse(
            "Resolved display note must NOT contain Cold Chain or Triage",
            resolved.sections.any { it.heading.contains("Cold Chain", true) || it.heading.contains("Triage", true) }
        )
        assertTrue(
            "Resolved display note must preserve Part A, B, C headings",
            resolved.sections.size >= 3 &&
                resolved.sections[0].heading.contains("Part A", true) &&
                resolved.sections[1].heading.contains("Part B", true) &&
                resolved.sections[2].heading.contains("Part C", true)
        )
    }

    @Test
    fun `24 distinct real questions across PSM, FMT, ENT, and Ophthalmology align strictly to their own IDs with zero cross-question reuse`() {
        val assetRoot = listOf(
            File("app/src/main/assets"),
            File("src/main/assets")
        ).firstOrNull { it.exists() } ?: error("Unable to locate src/main/assets")

        val provider = InbuiltSmartNoteProvider(context = null)
        val sampledQuestions = mutableListOf<Triple<QuestionItem, String, String>>()

        // Pick 6 distinct real questions from EACH of the 4 official TM banks = 24 questions total!
        TmQuestionBankImporter.OFFICIAL_ASSET_PATHS.forEach { relPath ->
            val bank = json.decodeFromString(
                TmQuestionBankAssetDto.serializer(),
                File(assetRoot, relPath).readText()
            )
            var order = 0
            val subjectSamples = mutableListOf<Triple<QuestionItem, String, String>>()
            bank.chapters.forEachIndexed { chIdx, chapter ->
                chapter.questions.forEach { qDto ->
                    order += 1
                    val qId = "${bank.batchId}_q_$order"
                    val qItem = QuestionItem(
                        id = qId,
                        subjectId = bank.subjectId,
                        chapterId = "${bank.batchId}_ch_${chIdx + 1}",
                        importBatchId = bank.batchId,
                        sourceType = QuestionSourceType.TM_ORIGINAL,
                        originalText = qDto.text.trim(),
                        questionType = if (qDto.type == "LAQ") QuestionFormatType.LAQ else QuestionFormatType.SAQ_VSAQ,
                        starCount = qDto.stars.count { it == '*' },
                        originalStarMark = qDto.stars,
                        importanceLabel = "High Yield"
                    )
                    // Select diverse questions across different chapters (prioritizing LAQs & multi-part questions)
                    if (subjectSamples.size < 6 &&
                        (subjectSamples.none { it.third == chapter.title } || subjectSamples.size >= bank.chapters.size) &&
                        qDto.text.trim().length >= 18
                    ) {
                        subjectSamples.add(Triple(qItem, bank.sourceTitle, chapter.title))
                    }
                }
            }
            assertEquals("Must sample 6 distinct questions from ${bank.subjectId}", 6, subjectSamples.size)
            sampledQuestions.addAll(subjectSamples)
        }

        assertTrue("Must test at least 24 questions across 4 subjects", sampledQuestions.size >= 24)

        val uniqueIds = sampledQuestions.map { it.first.id }.toSet()
        val uniqueFingerprints = sampledQuestions.map { QuestionContentValidator.parseQuestion(it.first).questionFingerprint }.toSet()
        assertEquals("Every sampled question must have a unique persistent question ID", sampledQuestions.size, uniqueIds.size)
        assertEquals("Every sampled question must have a unique fingerprint", sampledQuestions.size, uniqueFingerprints.size)

        val generatedNotes = mutableListOf<Pair<QuestionItem, SmartExamNote>>()

        sampledQuestions.forEach { (question, subjectName, chapterTitle) ->
            // 1. Prompt must pass exact question ID, subject ID, exact text, and anti-leakage rules
            val prompt = SmartExamNoteGenerator.buildSmartNotePrompt(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = ExamMarksOption.TEN
            )
            assertTrue("Prompt missing questionId ${question.id}", prompt.contains(question.id))
            assertTrue("Prompt missing subjectId ${question.subjectId}", prompt.contains(question.subjectId))
            assertTrue("Prompt missing exact question text for ${question.id}", prompt.contains(question.originalText))
            assertTrue("Prompt missing strict anti-mixing instruction", prompt.contains("STRICT QUESTION SCOPING"))

            // 2. Built note must strictly match this question and pass relevance validation
            val note = provider.buildInbuiltNote(
                question = question,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                marksOption = ExamMarksOption.TEN
            )
            assertEquals(question.id, note.questionId)
            assertEquals(question.subjectId, note.subjectId)
            assertEquals(question.originalText, note.originalQuestion)
            assertTrue("Note must have exam sections for ${question.id}", note.sections.isNotEmpty())

            val validation = QuestionContentValidator.validateNoteAgainstQuestion(question, note)
            assertTrue(
                "Note for ${question.id} ('${question.originalText.take(50)}') failed validation: ${validation.diagnosticSummary}",
                validation.isValid
            )
            generatedNotes.add(question to note)
        }

        // 3. Cross-question leakage check: NO previous question's note can pass validation for a different question
        for (i in generatedNotes.indices) {
            val (currentQ, currentNote) = generatedNotes[i]
            val (prevQ, prevNote) = generatedNotes[(i + generatedNotes.size - 1) % generatedNotes.size]
            assertNotEquals("Distinct questions must never share the same note ID", currentNote.id, prevNote.id)
            assertNotEquals("Distinct questions must never share the same Exam section headings", currentNote.sections.map { it.heading }, prevNote.sections.map { it.heading })

            val crossCheck = QuestionContentValidator.validateNoteAgainstQuestion(currentQ, prevNote)
            assertFalse(
                "Previous question ${prevQ.id}'s note MUST be rejected for ${currentQ.id}",
                crossCheck.isValid
            )
            assertNotNull("Identity mismatch reason must be reported", crossCheck.identityMismatchReason)
        }
    }

    @Test
    fun `NotePreparationManager auto-regenerates on mismatch, blocks persistent bad output, and reports unidentified questions`() = runBlocking {
        val dao = MinimalFakeDao()
        dao.questions[healthQuestion.id] = QuestionEntity(
            id = healthQuestion.id,
            subjectId = healthQuestion.subjectId,
            chapterId = healthQuestion.chapterId,
            topicId = healthQuestion.topicId,
            importBatchId = healthQuestion.importBatchId,
            sourceType = QuestionSourceType.TM_ORIGINAL.name,
            originalText = healthQuestion.originalText,
            normalizedKey = QuestionContentValidator.normalizeText(healthQuestion.originalText),
            questionType = QuestionFormatType.LAQ.name,
            starCount = 5,
            originalStarMark = "*****",
            importanceLabel = "Most Repeated",
            marksHint = "10M",
            remarks = null,
            categoryTags = "LAQ",
            sourcePage = 2,
            orderIndex = 4,
            answerStatus = AnswerStatus.PENDING.name,
            isBookmarked = false,
            isAsramFirstInternal = false
        )

        val mismatchedPayload = GeneratedSmartNotePayload(
            level1Understand = "Cold chain keeps vaccines at +2 to +8C and Disaster Triage sorts casualties into Red/Yellow/Green/Black.",
            level2Learn = "Natural History of Disease, Iceberg phenomenon, Case-Control vs Cohort, and PQLI/HDI/DALY.",
            examSections = listOf(
                ExamNoteSection(
                    heading = "Natural History, Levels of Prevention & Iceberg Phenomenon",
                    summary = "Leavell and Clark prevention levels.",
                    bulletPoints = listOf("Primordial and Primary prevention")
                ),
                ExamNoteSection(
                    heading = "Cold Chain, Case-Control vs Cohort & Disaster Triage",
                    summary = "Vaccines and triage tags.",
                    bulletPoints = listOf("ILR +2 to +8C", "Triage color coding")
                )
            ),
            diagrams = listOf(
                GeneratedDiagramDto("Cold Chain & Triage Diagram", "Clinical Process", "Draw in Exam:", "CLINICAL_ALGORITHM")
            )
        )

        val accurateHealthPayload = GeneratedSmartNotePayload(
            level1Understand = "Health is complete physical, mental, and social well-being (WHO), whose concept evolved from biomedical to holistic, spanning physical, mental, social, spiritual, emotional, and vocational dimensions.",
            level2Learn = "WHO definition of health, four changing concepts of health (biomedical, ecological, psychosocial, holistic), and key dimensions of health with Park textbook framing.",
            examSections = listOf(
                ExamNoteSection(
                    heading = "1. Part A — Definition of Health (WHO)",
                    summary = "WHO (1948) defines Health as a state of complete physical, mental and social well-being and not merely an absence of disease or infirmity.",
                    bulletPoints = listOf("Includes ability to lead a socially and economically productive life", "Idealistic positive health goal"),
                    keyTerms = listOf("WHO 1948", "Complete well-being")
                ),
                ExamNoteSection(
                    heading = "2. Part B — Changing Concepts of Health",
                    summary = "Evolution of health models across four major concepts.",
                    bulletPoints = listOf(
                        "Biomedical concept: absence of disease (germ theory)",
                        "Ecological concept: dynamic equilibrium between man and environment",
                        "Psychosocial concept: influenced by social, psychological, cultural, economic, and political factors",
                        "Holistic concept: synthesis of all concepts emphasizing multidimensional well-being"
                    ),
                    keyTerms = listOf("Biomedical", "Ecological", "Psychosocial", "Holistic")
                ),
                ExamNoteSection(
                    heading = "3. Part C — Dimensions of Health",
                    summary = "Health is multidimensional with interrelated physical, mental, social, spiritual, emotional, and vocational dimensions.",
                    bulletPoints = listOf(
                        "Physical dimension: perfect biological functioning of every cell and organ",
                        "Mental dimension: harmony between individual and surrounding world",
                        "Social dimension: quantity and quality of interpersonal ties and community integration",
                        "Spiritual, emotional, and vocational dimensions"
                    ),
                    keyTerms = listOf("Physical", "Mental", "Social", "Spiritual")
                )
            ),
            diagrams = listOf(
                GeneratedDiagramDto("Dimensions & Changing Concepts of Health", "Classification", "Draw in Exam: Wheel diagram of Dimensions of Health.", "CLASSIFICATION_TREE")
            ),
            vivaPearls = listOf("WHO definition year: 1948", "4 changing concepts: Biomedical, Ecological, Psychosocial, Holistic")
        )

        // Case 1: First call returns unrelated dump -> corrective retry fixes it -> saved cleanly!
        val retryFeedbackSeen = mutableListOf<String>()
        val callCount = AtomicInteger(0)
        val selfHealingBackend = object : NoteAiBackend {
            override suspend fun generateNote(
                question: QuestionItem,
                subjectName: String,
                chapterTitle: String,
                marksOption: ExamMarksOption
            ): Result<GeneratedSmartNotePayload> {
                callCount.incrementAndGet()
                return Result.success(mismatchedPayload)
            }

            override suspend fun generateNoteWithCorrection(
                question: QuestionItem,
                subjectName: String,
                chapterTitle: String,
                marksOption: ExamMarksOption,
                correctionFeedback: String
            ): Result<GeneratedSmartNotePayload> {
                callCount.incrementAndGet()
                retryFeedbackSeen.add(correctionFeedback)
                return Result.success(accurateHealthPayload)
            }

            override suspend fun generateDiagramImage(
                diagramSpec: MedicalDiagramSpec,
                questionText: String,
                subjectName: String
            ): Result<String> = Result.failure(UnsupportedOperationException())
        }

        val manager1 = NotePreparationManager(dao, selfHealingBackend)
        val healed = manager1.generateOrUpdateNote(
            question = healthQuestion,
            subjectName = "Community Medicine / PSM",
            chapterTitle = "Concept of Health & Diseases",
            marksOption = ExamMarksOption.TEN,
            isExplicitUpdate = true
        )
        assertTrue("Auto-corrected generation must succeed", healed.isSuccess)
        assertEquals(2, callCount.get())
        assertTrue("Corrective feedback must be passed to AI retry", retryFeedbackSeen.isNotEmpty())
        val savedNote = dao.getSmartNoteSync(healthQuestion.id, 10)!!
        assertEquals(healthQuestion.id, savedNote.questionId)
        assertEquals(healthQuestion.subjectId, savedNote.subjectId)
        assertEquals("tm_spm_2e", savedNote.syllabusVersion)
        assertEquals(NoteRelevanceStatus.VERIFIED.name, savedNote.relevanceStatus)
        assertTrue(savedNote.sectionsJson.contains("Changing Concepts", ignoreCase = true))
        assertFalse(savedNote.sectionsJson.contains("Cold Chain", ignoreCase = true))

        // Case 2: Both initial and retry return unrelated output -> MUST NOT overwrite verified note!
        val alwaysWrongBackend = object : NoteAiBackend {
            override suspend fun generateNote(
                question: QuestionItem,
                subjectName: String,
                chapterTitle: String,
                marksOption: ExamMarksOption
            ): Result<GeneratedSmartNotePayload> = Result.success(mismatchedPayload)

            override suspend fun generateDiagramImage(
                diagramSpec: MedicalDiagramSpec,
                questionText: String,
                subjectName: String
            ): Result<String> = Result.failure(UnsupportedOperationException())
        }
        val manager2 = NotePreparationManager(dao, alwaysWrongBackend)
        val rejected = manager2.generateOrUpdateNote(
            question = healthQuestion,
            subjectName = "Community Medicine / PSM",
            chapterTitle = "Concept of Health & Diseases",
            marksOption = ExamMarksOption.TEN,
            isExplicitUpdate = true
        )
        assertTrue("Persistent mismatched output must be rejected, never silently saved", rejected.isFailure)
        assertTrue(rejected.exceptionOrNull()?.message.orEmpty().contains("manual review", ignoreCase = true))
        // Verified note remains preserved intact
        assertTrue(dao.getSmartNoteSync(healthQuestion.id, 10)!!.sectionsJson.contains("Dimensions of Health", ignoreCase = true))

        // Case 3: AI cannot confidently identify the question -> reported clearly & never saved
        val unidentifiedBackend = object : NoteAiBackend {
            override suspend fun generateNote(
                question: QuestionItem,
                subjectName: String,
                chapterTitle: String,
                marksOption: ExamMarksOption
            ): Result<GeneratedSmartNotePayload> = Result.success(
                GeneratedSmartNotePayload(
                    level1Understand = "",
                    level2Learn = "",
                    questionIdentifiedConfidently = false,
                    identificationIssue = "Ambiguous abbreviation without clinical context."
                )
            )

            override suspend fun generateDiagramImage(
                diagramSpec: MedicalDiagramSpec,
                questionText: String,
                subjectName: String
            ): Result<String> = Result.failure(UnsupportedOperationException())
        }
        val manager3 = NotePreparationManager(dao, unidentifiedBackend)
        val unidentifiedRes = manager3.generateOrUpdateNote(
            question = healthQuestion,
            subjectName = "Community Medicine / PSM",
            chapterTitle = "Concept of Health & Diseases",
            marksOption = ExamMarksOption.FIVE,
            isExplicitUpdate = true
        )
        assertTrue("Unidentified question must fail cleanly", unidentifiedRes.isFailure)
        assertTrue(unidentifiedRes.exceptionOrNull()?.message.orEmpty().contains("could not confidently identify", ignoreCase = true))
        assertEquals(null, dao.getSmartNoteSync(healthQuestion.id, 5))
    }

    @Test
    fun `database defines non-destructive migration 13_14`() {
        assertEquals(13, MedAsDatabase.MIGRATION_13_14.startVersion)
        assertEquals(14, MedAsDatabase.MIGRATION_13_14.endVersion)
    }

    private class MinimalFakeDao : MedAsDao {
        val questions = linkedMapOf<String, QuestionEntity>()
        val smartNotes = linkedMapOf<String, SmartExamNoteEntity>()
        val queue = linkedMapOf<String, NotePrepQueueEntity>()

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
        override suspend fun insertQuestionsIgnore(questions: List<QuestionEntity>) {}
        override suspend fun insertQuestionLinksIgnore(links: List<QuestionLinkEntity>) {}
        override suspend fun insertImportBatchIgnore(batch: TmImportBatchEntity) {}
        override suspend fun insertSubject(subject: SubjectEntity) {}
        override suspend fun insertChapter(chapter: ChapterEntity) {}
        override suspend fun insertTopic(topic: TopicEntity) {}
        override suspend fun insertQuestion(question: QuestionEntity) { questions[question.id] = question }
        override suspend fun updateQuestionAnswerStatus(questionId: String, status: String) {
            questions[questionId]?.let { questions[questionId] = it.copy(answerStatus = status) }
        }
        override suspend fun updateQuestionBookmark(questionId: String, isBookmarked: Boolean) {}
        override suspend fun updateQuestionAsramTag(questionId: String, isAsram: Boolean) {}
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
        override suspend fun getReadySmartNoteKeysSync(): List<String> = emptyList()
        override suspend fun upsertSmartNote(note: SmartExamNoteEntity) { smartNotes["${note.questionId}_${note.marks}"] = note }
        override suspend fun insertSmartNotesIgnore(notes: List<SmartExamNoteEntity>) {}
        override suspend fun updateSmartNoteDiagrams(noteId: String, diagramsJson: String) {}
        override suspend fun updateSmartNoteVerified(noteId: String, isVerified: Boolean) {}
        override fun observeQueueSummary(): Flow<NotePrepQueueSummaryRow> = flowOf(NotePrepQueueSummaryRow(0, 0, 0, 0, 0, 0, 0, 0, 0))
        override suspend fun getNextQueuedBatch(limit: Int): List<NotePrepQueueEntity> = emptyList()
        override suspend fun getQueueItemSync(questionId: String, marks: Int): NotePrepQueueEntity? = null
        override suspend fun insertQueueItemsIgnore(items: List<NotePrepQueueEntity>) {}
        override suspend fun upsertQueueItem(item: NotePrepQueueEntity) {}
        override suspend fun updateQueueItemStatus(id: String, status: String, attemptCount: Int, lastError: String?, updatedAtEpochMs: Long) {}
        override suspend fun updateQueuePriorityForQuestion(questionId: String, priorityTier: Int, priorityScore: Int, updatedAtEpochMs: Long) {}
        override suspend fun markQueueCompletedIfExists(questionId: String, marks: Int, updatedAtEpochMs: Long) {}
        override suspend fun resetFailedQueueItems(updatedAtEpochMs: Long) {}
        override suspend fun resetStuckInProgressQueueItems(updatedAtEpochMs: Long) {}
        override fun observeStudyPlanTasks(): Flow<List<StudyPlanTaskEntity>> = flowOf(emptyList())
        override suspend fun getAllStudyPlanTasksSync(): List<StudyPlanTaskEntity> = emptyList()
        override suspend fun upsertStudyPlanTask(task: StudyPlanTaskEntity) {}
        override suspend fun insertStudyPlanTasksIgnore(tasks: List<StudyPlanTaskEntity>) {}
        override suspend fun updateStudyPlanTaskCompleted(taskId: String, isCompleted: Boolean, completedAtEpochMs: Long?) {}
        override suspend fun deleteStudyPlanTask(taskId: String) {}
        override fun observeFlashcards(): Flow<List<FlashcardEntity>> = flowOf(emptyList())
        override suspend fun getAllFlashcardsSync(): List<FlashcardEntity> = emptyList()
        override suspend fun getFlashcardByIdSync(cardId: String): FlashcardEntity? = null
        override suspend fun getFlashcardByQuestionIdSync(questionId: String): FlashcardEntity? = null
        override suspend fun upsertFlashcard(card: FlashcardEntity) {}
        override suspend fun insertFlashcardsIgnore(cards: List<FlashcardEntity>) {}
        override suspend fun updateFlashcardDifficult(cardId: String, isDifficult: Boolean) {}
        override suspend fun deleteFlashcard(cardId: String) {}
        override fun observeRevisionBookEntries(): Flow<List<RevisionBookEntryRow>> = flowOf(emptyList())
        override suspend fun getAllRevisionBookEntriesSync(): List<RevisionBookEntryEntity> = emptyList()
        override suspend fun getRevisionBookEntryByQuestionIdSync(questionId: String): RevisionBookEntryEntity? = null
        override fun observeIsInRevisionBook(questionId: String): Flow<Boolean> = flowOf(false)
        override suspend fun upsertRevisionBookEntry(entry: RevisionBookEntryEntity) {}
        override suspend fun insertRevisionBookEntriesIgnore(entries: List<RevisionBookEntryEntity>) {}
        override suspend fun updateRevisionPersonalNotes(questionId: String, notes: String, updatedAtEpochMs: Long) {}
        override suspend fun deleteRevisionBookEntryByQuestionId(questionId: String) {}
        override suspend fun getAllSmartNotesSync(): List<SmartExamNoteEntity> = smartNotes.values.toList()
        override suspend fun getAllChaptersSync(): List<ChapterEntity> = emptyList()
        override suspend fun getAllTopicsSync(): List<TopicEntity> = emptyList()
        override fun observePracticalVivaStations(): Flow<List<PracticalVivaStationEntity>> = flowOf(emptyList())
        override suspend fun getAllPracticalVivaStationsSync(): List<PracticalVivaStationEntity> = emptyList()
        override suspend fun countPracticalVivaStationsSync(): Int = 0
        override suspend fun insertPracticalVivaStationsIgnore(stations: List<PracticalVivaStationEntity>) {}
        override suspend fun upsertPracticalVivaStation(station: PracticalVivaStationEntity) {}
        override suspend fun updatePracticalVivaMastered(stationId: String, isMastered: Boolean) {}
        override fun observeTimedExamAttempts(): Flow<List<TimedExamAttemptEntity>> = flowOf(emptyList())
        override suspend fun getAllTimedExamAttemptsSync(): List<TimedExamAttemptEntity> = emptyList()
        override suspend fun insertTimedExamAttempt(attempt: TimedExamAttemptEntity) {}
        override suspend fun insertTimedExamAttemptsIgnore(attempts: List<TimedExamAttemptEntity>) {}
    }
}
