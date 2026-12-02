package com.example

import com.example.data.importer.QuestionSimilarityDetector
import com.example.data.importer.TmQuestionBankAssetDto
import com.example.data.importer.TmQuestionBankImporter
import com.example.data.local.QuestionEntity
import com.example.domain.model.AnswerStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionLinkType
import com.example.domain.model.QuestionSourceType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Stage2TmImportTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun loadAsset(relativeAssetPath: String): TmQuestionBankAssetDto {
        val candidates = listOf(
            File("src/main/assets/$relativeAssetPath"),
            File("app/src/main/assets/$relativeAssetPath")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate asset file $relativeAssetPath from ${File(".").absolutePath}")
        return json.decodeFromString(TmQuestionBankAssetDto.serializer(), file.readText())
    }

    @Test
    fun `all four official TM JSON assets parse with exact verified question and chapter counts`() {
        val ophth = loadAsset("tm_qbank/ophthalmology_tm_1e.json")
        val ent = loadAsset("tm_qbank/ent_tm_1e.json")
        val fmt = loadAsset("tm_qbank/fmt_tm_1e.json")
        val spm = loadAsset("tm_qbank/spm_tm_2e.json")

        assertEquals("subj_ophth", ophth.subjectId)
        assertEquals(22, ophth.chapters.size)
        assertEquals(219, ophth.chapters.sumOf { it.questions.size })

        assertEquals("subj_ent", ent.subjectId)
        assertEquals(56, ent.chapters.size)
        assertEquals(237, ent.chapters.sumOf { it.questions.size })

        assertEquals("subj_fmt_y3", fmt.subjectId)
        assertEquals(17, fmt.chapters.size)
        assertEquals(189, fmt.chapters.sumOf { it.questions.size })

        assertEquals("subj_psm", spm.subjectId)
        assertEquals(22, spm.chapters.size)
        assertEquals(339, spm.chapters.sumOf { it.questions.size })

        val totalQuestions = listOf(ophth, ent, fmt, spm).sumOf { bank ->
            bank.chapters.sumOf { it.questions.size }
        }
        assertEquals(984, totalQuestions)

        // Ensure exact verbatim star ratings are preserved across all 4 banks
        val allQuestions = listOf(ophth, ent, fmt, spm).flatMap { it.chapters }.flatMap { it.questions }
        val distinctStars = allQuestions.map { it.stars }.toSet()
        assertEquals(setOf("*", "***", "****", "*****", "******", "*******"), distinctStars)
    }

    @Test
    fun `category tag inference classifies definitions differences diagrams and high-yield accurately`() {
        val defDiffTags = TmQuestionBankImporter.inferCategoryTags(
            text = "Define Emmetropia and differentiate between Scleritis and Episcleritis with a neat labelled diagram.",
            questionType = QuestionFormatType.LAQ,
            starCount = 5
        )
        assertTrue("LAQ" in defDiffTags)
        assertTrue("High-Yield" in defDiffTags)
        assertTrue("Definition" in defDiffTags)
        assertTrue("Difference" in defDiffTags)
        assertTrue("Diagram-Based" in defDiffTags)

        val unstarredTags = TmQuestionBankImporter.inferCategoryTags(
            text = "Pseudo pterygium",
            questionType = QuestionFormatType.SAQ_VSAQ,
            starCount = 0
        )
        assertTrue("High-Yield" !in unstarredTags)
        assertTrue("Short Note" in unstarredTags)
    }

    @Test
    fun `custom TM text parser supports chapters sections stars and rejects blank input`() {
        val sampleText = """
            # Diseases of Cornea
            LAQ
            1. ***** Define Bacterial Corneal Ulcer and discuss its management (10M)
            SAQ
            *** Differentiate between Scleritis and Episcleritis
            Coloboma of iris
        """.trimIndent()

        val parsed = TmQuestionBankImporter.parseCustomTmText(
            batchId = "custom_test",
            subjectId = "subj_ophth",
            sourceTitle = "My Custom TM",
            rawText = sampleText
        )

        assertEquals(1, parsed.chapters.size)
        assertEquals("Diseases of Cornea", parsed.chapters.first().title)
        val qs = parsed.chapters.first().questions
        assertEquals(3, qs.size)
        assertEquals("LAQ", qs[0].type)
        assertEquals("*****", qs[0].stars)
        assertEquals("10M", qs[0].marksHint)
        assertEquals("SAQ_VSAQ", qs[1].type)
        assertEquals("***", qs[1].stars)
        assertEquals("", qs[2].stars)

        val emptyFailure = runCatching {
            TmQuestionBankImporter.parseCustomTmText("b1", "subj_ophth", "Empty.txt", "   \n  ")
        }
        assertTrue(emptyFailure.isFailure)
    }

    @Test
    fun `similarity detector links exact duplicates overlapping concepts and cross-subject topics without removing originals`() {
        val q1 = QuestionEntity(
            id = "q1",
            subjectId = "subj_ophth",
            chapterId = "ch1",
            topicId = null,
            importBatchId = "b1",
            sourceType = QuestionSourceType.TM_ORIGINAL.name,
            originalText = "Write a short note on VISION 2020 right to sight",
            normalizedKey = TmQuestionBankImporter.normalizeQuestionKey("Write a short note on VISION 2020 right to sight"),
            questionType = QuestionFormatType.SAQ_VSAQ.name,
            starCount = 5,
            originalStarMark = "*****",
            importanceLabel = "Most Repeated (*****)",
            marksHint = null,
            remarks = null,
            categoryTags = "SAQ|High-Yield",
            sourcePage = 10,
            orderIndex = 1,
            answerStatus = AnswerStatus.PENDING.name
        )
        val q2 = q1.copy(
            id = "q2",
            subjectId = "subj_psm",
            chapterId = "ch2",
            originalText = "VISION 2020 right to sight.",
            normalizedKey = TmQuestionBankImporter.normalizeQuestionKey("VISION 2020 right to sight.")
        )
        val q3 = q1.copy(
            id = "q3",
            subjectId = "subj_ophth",
            chapterId = "ch3",
            originalText = "VISION 2020.",
            normalizedKey = TmQuestionBankImporter.normalizeQuestionKey("VISION 2020.")
        )

        val links = QuestionSimilarityDetector.detectLinks(listOf(q1, q2, q3))
        assertTrue(links.any { it.questionId == "q1" && it.relatedQuestionId == "q2" && it.linkType == QuestionLinkType.CROSS_SUBJECT.name })
        assertTrue(links.any { it.questionId == "q1" && it.relatedQuestionId == "q3" && it.linkType == QuestionLinkType.OVERLAPPING.name })
    }
}
