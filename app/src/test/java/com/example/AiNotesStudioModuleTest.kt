package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MedAsDatabase
import com.example.data.notesstudio.AiNotesStudioBackend
import com.example.data.notesstudio.AiNotesStudioRepository
import com.example.data.notesstudio.GeneratedFlashcardDraft
import com.example.data.notesstudio.UploadFileInput
import com.example.domain.model.ActiveRecallPrompt
import com.example.domain.model.AiFlashcardCategory
import com.example.domain.model.ExamOrientedNotesBundle
import com.example.domain.model.FlashcardRecallAction
import com.example.domain.model.MarkWiseExamAnswer
import com.example.domain.model.NotePageAsset
import com.example.domain.model.NotesStudioWorkflowStatus
import com.example.domain.model.NotesUploadSourceType
import com.example.domain.model.OcrDiagramCallout
import com.example.domain.model.OcrExtractionPayload
import com.example.domain.model.OcrTableBlock
import com.example.domain.model.OcrUnclearSection
import com.example.domain.model.StructuredNoteSection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class)
class AiNotesStudioModuleTest {

    private lateinit var context: Context
    private lateinit var db: MedAsDatabase
    private lateinit var repo: AiNotesStudioRepository

    private val adminUid = "admin_faculty_1"
    private val adminName = "Dr. Sharma"
    private val studentUid = "student_mbbs_1"

    private val fakeAiBackend = object : AiNotesStudioBackend {
        override suspend fun extractOcr(
            pages: List<NotePageAsset>,
            mbbsYearLabel: String,
            subjectName: String,
            unitTitle: String,
            chapterTitle: String,
            topicTitle: String,
            subtopicTitle: String
        ): Result<OcrExtractionPayload> = Result.success(
            OcrExtractionPayload(
                extractedFullText = "[Page 1] Acute Suppurative Otitis Media (ASOM): 4 stages — Tubal occlusion, Presuppuration, Suppuration, Resolution. [UNREADABLE]\n[Page 2] Diagram: Bulging Tympanic Membrane with Lighthouse Sign. First-line drug: Amoxicillin.",
                recognizedHeadings = listOf("Definition", "Stages of ASOM", "Management"),
                recognizedFormulas = listOf("Amoxicillin dose = 40-50 mg/kg/day"),
                medicalTerminology = listOf("Tympanic membrane", "Myringotomy", "Streptococcus pneumoniae"),
                extractedTables = listOf(
                    OcrTableBlock(
                        title = "Stages of ASOM",
                        pageNumber = 1,
                        headers = listOf("Stage", "Otoscopic Finding"),
                        rows = listOf(
                            listOf("Tubal Occlusion", "Retracted drum"),
                            listOf("Suppuration", "Red bulging drum, lighthouse sign")
                        )
                    )
                ),
                extractedDiagrams = listOf(
                    OcrDiagramCallout(
                        diagramTitle = "Bulging Tympanic Membrane",
                        pageNumber = 2,
                        labels = listOf("Pars tensa", "Handle of malleus", "Postero-inferior myringotomy site"),
                        explanation = "Curvilinear J-shaped incision in postero-inferior quadrant.",
                        needsManualReview = true
                    )
                ),
                unclearSections = listOf(
                    OcrUnclearSection(
                        pageNumber = 1,
                        locationHint = "Bottom margin line 3",
                        rawSnippet = "[UNREADABLE]",
                        reason = "Smudged handwritten word; not guessed"
                    )
                ),
                qualityWarnings = listOf("Page 1 has 1 unreadable margin word requiring Admin review.")
            )
        )

        override suspend fun generateExamNotes(
            verifiedOcr: OcrExtractionPayload,
            mbbsYearLabel: String,
            subjectName: String,
            unitTitle: String,
            chapterTitle: String,
            topicTitle: String,
            subtopicTitle: String,
            markPatterns: List<Int>,
            totalPages: Int
        ): Result<ExamOrientedNotesBundle> = Result.success(
            ExamOrientedNotesBundle(
                topicSummary = "Structured MBBS exam notes for $topicTitle preserving uploaded faculty content.",
                sections = listOf(
                    StructuredNoteSection(
                        sectionKey = "DEFINITION",
                        title = "1. Definition & Etiology",
                        uploadedSourcePoints = listOf("Acute inflammation of middle ear cleft by pyogenic organisms (Page 1)."),
                        supplementaryAiExplanations = listOf("Most frequent route of spread is via the Eustachian tube."),
                        sourcePageRefs = listOf(1),
                        clinicalCorrelation = "Higher incidence in infants due to shorter, wider, horizontal Eustachian tube."
                    ),
                    StructuredNoteSection(
                        sectionKey = "TREATMENT_MANAGEMENT",
                        title = "2. Treatment & Management",
                        uploadedSourcePoints = listOf("First-line antibiotic: Amoxicillin 40-50 mg/kg/day (Page 2)."),
                        supplementaryAiExplanations = listOf("Myringotomy is indicated for bulging drum with severe unremitting pain."),
                        sourcePageRefs = listOf(2)
                    )
                ),
                markWiseAnswers = markPatterns.map { m ->
                    MarkWiseExamAnswer(
                        marks = m,
                        questionPrompt = "$m-Mark University Exam Question on $topicTitle",
                        openingStatement = "Structured $m-mark MBBS answer for $topicTitle.",
                        uploadedSourcePoints = listOf("Stages of ASOM (Page 1)", "Amoxicillin first-line (Page 2)"),
                        supplementaryExamPoints = listOf("Include neat labelled myringotomy quadrant diagram."),
                        diagramOrTableHint = "Draw tympanic membrane quadrants with J-shaped incision.",
                        keyTermsToUnderline = listOf("Lighthouse sign", "Myringotomy", "Amoxicillin"),
                        sourcePageRefs = listOf(1, 2)
                    )
                },
                importantTables = verifiedOcr.extractedTables,
                importantDiagrams = verifiedOcr.extractedDiagrams,
                activeRecallQuestions = listOf(
                    ActiveRecallPrompt(
                        id = "ar_1",
                        question = "Which quadrant is used for myringotomy in ASOM?",
                        expectedKeyPoints = listOf("Postero-inferior quadrant (J-shaped incision)"),
                        sourcePageRef = 2
                    )
                ),
                medicallyQuestionableFlags = listOf("Verify pediatric max daily dose cap before publishing."),
                modelUsed = "gemini-4-hydrogen"
            )
        )

        override suspend fun generateFlashcards(
            verifiedOcr: OcrExtractionPayload,
            examNotes: ExamOrientedNotesBundle,
            subjectName: String,
            chapterTitle: String,
            topicTitle: String
        ): Result<List<GeneratedFlashcardDraft>> = Result.success(
            listOf(
                GeneratedFlashcardDraft(AiFlashcardCategory.QA_CARD.name, "What is the first-line antibiotic for ASOM?", "Amoxicillin (40-50 mg/kg/day).", 2, "First-line drug: Amoxicillin", false),
                GeneratedFlashcardDraft(AiFlashcardCategory.DEFINITION_CLASSIFICATION.name, "List the 4 classical stages of ASOM.", "Tubal occlusion, Presuppuration, Suppuration, Resolution.", 1, "4 stages", false),
                GeneratedFlashcardDraft(AiFlashcardCategory.FACTS_DIFFERENCES.name, "Which quadrant is used for myringotomy in ASOM vs serous otitis media?", "Postero-inferior in ASOM; antero-inferior for grommet in SOM.", 2, "Postero-inferior myringotomy site", true),
                GeneratedFlashcardDraft(AiFlashcardCategory.CLINICAL_CASE.name, "Child with earache, fever, and pulsatile light reflex from perforated drum. Name the sign.", "Lighthouse sign (stage of suppuration).", 2, "Lighthouse Sign", false),
                GeneratedFlashcardDraft(AiFlashcardCategory.INVESTIGATION_DIAGNOSIS.name, "Key otoscopic finding in stage of suppuration?", "Red, bulging tympanic membrane with loss of landmarks.", 1, "Red bulging drum", false),
                GeneratedFlashcardDraft(AiFlashcardCategory.HIGH_YIELD_EXAM.name, "Most common bacterial pathogen causing ASOM?", "Streptococcus pneumoniae.", 1, "Streptococcus pneumoniae", false)
            )
        )
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AiNotesStudioRepository(
            context = context,
            dao = db.aiNotesStudioDao(),
            aiBackend = fakeAiBackend,
            enableCloudSync = false
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun multiPageUpload_preservesOrder_supportsReorderReplaceDelete_andVersionHistory() = runBlocking {
        // Non-admin upload MUST be rejected
        val nonAdminAttempt = repo.createUploadPackageFromFiles(
            isAdmin = false,
            adminUid = studentUid,
            adminName = "Student",
            mbbsYearId = "year_3",
            mbbsYearLabel = "Third MBBS",
            subjectId = "subj_ent",
            subjectName = "ENT",
            unitTitle = "Unit I",
            chapterTitle = "Middle Ear",
            topicTitle = "ASOM",
            subtopicTitle = "Stages",
            linkedScheduleTopicId = "sched_t1",
            linkedSyllabusTopicId = null,
            sourceType = NotesUploadSourceType.HANDWRITTEN_NOTES,
            configuredMarkPatterns = listOf(2, 5, 10, 15),
            files = listOf(UploadFileInput("p1.jpg", "image/jpeg", byteArrayOf(1, 2, 3)))
        )
        assertTrue("Non-admin upload must be blocked", nonAdminAttempt.isFailure)

        // Admin uploads 3 pages in order
        val uploaded = repo.createUploadPackageFromFiles(
            isAdmin = true,
            adminUid = adminUid,
            adminName = adminName,
            mbbsYearId = "year_3",
            mbbsYearLabel = "Third MBBS",
            subjectId = "subj_ent",
            subjectName = "ENT",
            unitTitle = "Unit I",
            chapterTitle = "Diseases of Middle Ear",
            topicTitle = "Acute Suppurative Otitis Media",
            subtopicTitle = "Stages & Management",
            linkedScheduleTopicId = "sched_t1",
            linkedSyllabusTopicId = null,
            sourceType = NotesUploadSourceType.IMAGE_SET,
            configuredMarkPatterns = listOf(2, 5, 10, 15),
            files = listOf(
                UploadFileInput("page1.jpg", "image/jpeg", "Page 1 bytes".toByteArray()),
                UploadFileInput("page2.jpg", "image/jpeg", "Page 2 bytes".toByteArray()),
                UploadFileInput("page3.pdf", "application/pdf", "Page 3 pdf bytes".toByteArray())
            )
        ).getOrThrow()

        assertEquals(3, uploaded.pages.size)
        assertEquals(listOf("page1.jpg", "page2.jpg", "page3.pdf"), uploaded.pages.map { it.fileName })
        assertEquals(listOf(1, 2, 3), uploaded.pages.map { it.pageOrder })
        assertTrue("Original files must be persisted on disk", uploaded.pages.all { File(it.localFilePath).exists() })
        assertTrue("SHA-256 integrity checksum must be recorded", uploaded.pages.all { it.sha256Checksum.length == 64 })

        // Reorder page 3 -> index 0
        val reordered = repo.reorderPages(true, adminUid, adminName, uploaded.packageId, 2, 0).getOrThrow()
        assertEquals(listOf("page3.pdf", "page1.jpg", "page2.jpg"), reordered.pages.map { it.fileName })
        assertEquals(listOf(1, 2, 3), reordered.pages.map { it.pageOrder })
        assertEquals(2, reordered.versionNumber)

        // Replace page 2
        val replaced = repo.replacePage(
            isAdmin = true,
            adminUid = adminUid,
            adminName = adminName,
            packageId = uploaded.packageId,
            pageId = reordered.pages[1].pageId,
            replacement = UploadFileInput("page1_retake_clear.jpg", "image/jpeg", "Clearer scan".toByteArray())
        ).getOrThrow()
        assertEquals("page1_retake_clear.jpg", replaced.pages[1].fileName)
        assertEquals(3, replaced.versionNumber)

        val versions = db.aiNotesStudioDao().getVersionsForPackageSync(uploaded.packageId)
        assertEquals(3, versions.size)
        assertEquals("PAGE_REPLACED", versions.first().action)

        // Delete package and confirm deletion audit entry preserved
        repo.deletePackage(true, adminUid, adminName, uploaded.packageId, "Cleanup test").getOrThrow()
        val afterDelete = db.aiNotesStudioDao().getPackageByIdSync(uploaded.packageId)
        assertEquals(null, afterDelete)
        val versionsAfterDelete = db.aiNotesStudioDao().getVersionsForPackageSync(uploaded.packageId)
        assertTrue(versionsAfterDelete.any { it.action == "DELETED" })
    }

    @Test
    fun ocrVerification_examNotesGeneration_adminApproval_andStrictStudentAccessIsolation() = runBlocking {
        val uploaded = repo.createUploadPackageFromFiles(
            isAdmin = true,
            adminUid = adminUid,
            adminName = adminName,
            mbbsYearId = "year_3",
            mbbsYearLabel = "Third MBBS",
            subjectId = "subj_ent",
            subjectName = "ENT",
            unitTitle = "Unit I",
            chapterTitle = "Middle Ear",
            topicTitle = "Acute Suppurative Otitis Media",
            subtopicTitle = "Management",
            linkedScheduleTopicId = "sched_asom",
            linkedSyllabusTopicId = null,
            sourceType = NotesUploadSourceType.HANDWRITTEN_NOTES,
            configuredMarkPatterns = listOf(2, 5, 10, 15),
            files = listOf(
                UploadFileInput("asom_p1.jpg", "image/jpeg", "Handwritten p1".toByteArray()),
                UploadFileInput("asom_p2.jpg", "image/jpeg", "Handwritten p2".toByteArray())
            )
        ).getOrThrow()

        // 1. Run OCR extraction -> preserves unclear handwriting flags without guessing
        val afterOcr = repo.runOcrExtraction(true, adminUid, adminName, uploaded.packageId).getOrThrow()
        assertNotNull(afterOcr.ocrExtraction)
        assertEquals(1, afterOcr.ocrExtraction!!.unclearSections.size)
        assertFalse("OCR must require explicit Admin verification", afterOcr.ocrExtraction!!.isVerifiedByAdmin)

        // Cannot generate exam notes before Admin verifies OCR
        assertTrue(
            "Note generation before OCR verification must fail",
            repo.generateNotesAndFlashcards(true, adminUid, adminName, uploaded.packageId).isFailure
        )

        // 2. Admin verifies OCR
        val verified = repo.saveAndVerifyOcr(
            isAdmin = true,
            adminUid = adminUid,
            adminName = adminName,
            packageId = uploaded.packageId,
            editedFullText = afterOcr.ocrExtraction!!.extractedFullText.replace("[UNREADABLE]", "Complications: Mastoiditis"),
            adminVerificationNote = "Confirmed word from original register"
        ).getOrThrow()
        assertTrue(verified.ocrExtraction!!.isVerifiedByAdmin)

        // 3. Generate Exam-Oriented Notes (2, 5, 10, 15 marks) + Instant Flashcards -> MUST REMAIN UNPUBLISHED!
        val drafted = repo.generateNotesAndFlashcards(true, adminUid, adminName, uploaded.packageId, listOf(2, 5, 10, 15)).getOrThrow()
        assertEquals(NotesStudioWorkflowStatus.AI_DRAFT_READY, drafted.workflowStatus)
        assertEquals(listOf(2, 5, 10, 15), drafted.examNotes!!.markWiseAnswers.map { it.marks })
        assertTrue("Uploaded source vs AI supplementary must both be separated", drafted.examNotes!!.sections.all {
            it.uploadedSourcePoints.isNotEmpty() && it.supplementaryAiExplanations.isNotEmpty()
        })
        assertEquals(6, drafted.flashcardCount)

        // STRICT SECURITY CHECK: Student MUST NOT access unpublished draft package or draft flashcards!
        assertTrue("Student must be denied access to unpublished AI draft", repo.getPublishedPackageForStudentSync(uploaded.packageId).isFailure)
        assertTrue("Student published list must not contain drafts", repo.getPublishedPackagesForStudentSync().isEmpty())
        assertTrue("Student published flashcards must be empty before Admin approval", db.aiNotesStudioDao().getPublishedFlashcardsSync().isEmpty())

        // Non-admin CANNOT approve/publish
        assertTrue(repo.approveAndPublishPackage(false, studentUid, "Student", uploaded.packageId).isFailure)

        // 4. Admin approves & publishes -> immediately accessible to Students!
        val published = repo.approveAndPublishPackage(true, adminUid, adminName, uploaded.packageId, "Verified accurate").getOrThrow()
        assertEquals(NotesStudioWorkflowStatus.APPROVED_PUBLISHED, published.workflowStatus)

        val studentView = repo.getPublishedPackageForStudentSync(uploaded.packageId).getOrThrow()
        assertEquals("Acute Suppurative Otitis Media", studentView.topicTitle)
        assertEquals("sched_asom", studentView.linkedScheduleTopicId)
        val studentCards = db.aiNotesStudioDao().getPublishedFlashcardsSync()
        assertEquals(6, studentCards.size)
        // Verify all 6 flashcard categories are present
        assertEquals(AiFlashcardCategory.entries.toSet(), studentCards.map { AiFlashcardCategory.fromRaw(it.category) }.toSet())

        // 5. Admin withdraws material -> immediately hidden again from Students!
        val withdrawn = repo.withdrawPublishedPackage(true, adminUid, adminName, uploaded.packageId, "Revising dosage table").getOrThrow()
        assertEquals(NotesStudioWorkflowStatus.WITHDRAWN, withdrawn.workflowStatus)
        assertTrue("Withdrawn package must be hidden from Student", repo.getPublishedPackageForStudentSync(uploaded.packageId).isFailure)
        assertTrue("Withdrawn flashcards must be hidden from Student", db.aiNotesStudioDao().getPublishedFlashcardsSync().isEmpty())
    }

    @Test
    fun spacedRepetition_prioritizesDifficultCardsMoreFrequently_andTracksStudentRevision() = runBlocking {
        val pkg = repo.createUploadPackageFromFiles(
            isAdmin = true,
            adminUid = adminUid,
            adminName = adminName,
            mbbsYearId = "year_3",
            mbbsYearLabel = "Third MBBS",
            subjectId = "subj_ent",
            subjectName = "ENT",
            unitTitle = "Unit I",
            chapterTitle = "Middle Ear",
            topicTitle = "ASOM",
            subtopicTitle = "",
            linkedScheduleTopicId = "sched_sr",
            linkedSyllabusTopicId = null,
            sourceType = NotesUploadSourceType.PRINTED_NOTES,
            configuredMarkPatterns = listOf(5, 10),
            files = listOf(UploadFileInput("p1.txt", "text/plain", "ASOM printed notes".toByteArray()))
        ).getOrThrow()

        repo.runOcrExtraction(true, adminUid, adminName, pkg.packageId).getOrThrow()
        repo.saveAndVerifyOcr(true, adminUid, adminName, pkg.packageId, "Verified ASOM text", "OK").getOrThrow()
        repo.generateNotesAndFlashcards(true, adminUid, adminName, pkg.packageId, listOf(5, 10)).getOrThrow()
        repo.approveAndPublishPackage(true, adminUid, adminName, pkg.packageId).getOrThrow()

        val cards = db.aiNotesStudioDao().getPublishedFlashcardsSync()
        val cardHard = cards[0]
        val cardEasy = cards[1]
        val t0 = 1_700_000_000_000L

        // Student marks card 0 "Don't Know" -> difficult, lapseCount = 1, next review in 2 minutes
        val afterDontKnow = repo.recordFlashcardRecall(studentUid, cardHard.cardId, FlashcardRecallAction.DONT_KNOW, nowMs = t0).getOrThrow()
        assertTrue(afterDontKnow.isDifficult)
        assertEquals(1, afterDontKnow.lapseCount)
        assertEquals(0, afterDontKnow.intervalDays)

        // Student marks card 1 "Know" twice -> interval grows 1d -> 3d, not difficult
        val afterKnow1 = repo.recordFlashcardRecall(studentUid, cardEasy.cardId, FlashcardRecallAction.KNOW, nowMs = t0).getOrThrow()
        assertEquals(1, afterKnow1.intervalDays)
        val afterKnow2 = repo.recordFlashcardRecall(studentUid, cardEasy.cardId, FlashcardRecallAction.KNOW, nowMs = t0 + 86_400_000L).getOrThrow()
        assertEquals(3, afterKnow2.intervalDays)
        assertFalse(afterKnow2.isDifficult)

        assertTrue(
            "Difficult card must be scheduled much sooner than mastered card",
            afterDontKnow.nextReviewAtEpochMs < afterKnow1.nextReviewAtEpochMs
        )

        // Track student topic revision & recall progress
        val prog = repo.recordStudentStudyAction(
            studentUid = studentUid,
            packageId = pkg.packageId,
            markNotesRevised = true,
            markOriginalViewed = true,
            incrementRecallAnswered = true
        ).getOrThrow()
        assertTrue(prog.notesRevised)
        assertTrue(prog.originalNotesViewed)
        assertEquals(1, prog.revisionCount)
        assertEquals(1, prog.recallQuestionsAnswered)
        assertEquals(3, prog.flashcardsReviewedCount)
    }
}
