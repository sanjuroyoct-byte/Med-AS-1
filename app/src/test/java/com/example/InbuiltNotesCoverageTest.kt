package com.example

import com.example.data.importer.TmQuestionBankAssetDto
import com.example.data.importer.TmQuestionBankImporter
import com.example.data.notes.InbuiltSmartNoteProvider
import com.example.domain.model.AnswerStatus
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class InbuiltNotesCoverageTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `every official TM question across all 4 subjects has immediate inbuilt 3-level notes and labelled diagrams for all marks`() {
        val assetRoot = listOf(
            File("app/src/main/assets"),
            File("src/main/assets")
        ).firstOrNull { it.exists() } ?: error("Unable to locate src/main/assets")

        val provider = InbuiltSmartNoteProvider(context = null)
        var totalQuestionsChecked = 0

        TmQuestionBankImporter.OFFICIAL_ASSET_PATHS.forEach { relPath ->
            val raw = File(assetRoot, relPath).readText()
            val bank = json.decodeFromString(TmQuestionBankAssetDto.serializer(), raw)
            var order = 0
            bank.chapters.forEach { chapter ->
                chapter.questions.forEach { qDto ->
                    order += 1
                    totalQuestionsChecked += 1
                    val qId = "${bank.batchId}_q_$order"
                    val questionItem = QuestionItem(
                        id = qId,
                        subjectId = bank.subjectId,
                        chapterId = "${bank.batchId}_ch",
                        sourceType = QuestionSourceType.TM_ORIGINAL,
                        originalText = qDto.text.trim(),
                        questionType = if (qDto.type == "LAQ") QuestionFormatType.LAQ else QuestionFormatType.SAQ_VSAQ,
                        starCount = qDto.stars.count { it == '*' },
                        originalStarMark = qDto.stars,
                        importanceLabel = "High Yield",
                        answerStatus = AnswerStatus.PENDING
                    )

                    val diagMatch = provider.resolveNoteWithDiagnostics(
                        question = questionItem,
                        subjectName = bank.sourceTitle,
                        chapterTitle = chapter.title,
                        marksOption = ExamMarksOption.TEN
                    )
                    val relevance = com.example.data.notes.QuestionContentValidator.validateNoteAgainstQuestion(
                        question = questionItem,
                        note = diagMatch.note
                    )
                    assertTrue(
                        "Question $qId ('${qDto.text.take(60)}') in ${bank.subjectId} / ${chapter.title} failed strict relevance check: ${relevance.diagnosticSummary}",
                        relevance.isValid
                    )
                    assertEquals(qId, diagMatch.note.questionId)
                    assertEquals(bank.subjectId, diagMatch.note.subjectId)

                    ExamMarksOption.entries.forEach { marksOpt ->
                        val note = provider.buildInbuiltNote(
                            question = questionItem,
                            subjectName = bank.sourceTitle,
                            chapterTitle = chapter.title,
                            marksOption = marksOpt
                        )
                        assertEquals(marksOpt.marks, note.marks)
                        assertEquals(NoteGenerationStatus.READY_COMPLETE, note.generationStatus)
                        assertTrue("level1Understand blank for $qId (${marksOpt.marks}M)", note.level1Understand.isNotBlank())
                        assertTrue("level2Learn blank for $qId (${marksOpt.marks}M)", note.level2Learn.isNotBlank())
                        assertTrue("sections empty for $qId (${marksOpt.marks}M)", note.sections.isNotEmpty())
                        assertTrue(
                            "section bullets empty for $qId (${marksOpt.marks}M)",
                            note.sections.all { it.bulletPoints.isNotEmpty() }
                        )
                        assertTrue("diagrams empty for $qId (${marksOpt.marks}M)", note.diagrams.isNotEmpty())
                        assertTrue(
                            "diagram nodes < 2 for $qId (${marksOpt.marks}M)",
                            note.diagrams.all { it.nodes.size >= 2 }
                        )
                        assertTrue("vivaPearls empty for $qId (${marksOpt.marks}M)", note.vivaPearls.isNotEmpty())
                    }
                }
            }
        }

        assertEquals("Expected all 984 TM questions verified", 984, totalQuestionsChecked)
    }

    @Test
    fun `custom user-added syllabus question receives immediate structured offline answer and labelled diagram`() {
        val provider = InbuiltSmartNoteProvider(context = null)
        val customQ = QuestionItem(
            id = "custom_q_1",
            subjectId = "subj_custom_obs",
            chapterId = "chap_custom_1",
            sourceType = QuestionSourceType.ADDITIONAL_SYLLABUS,
            originalText = "Explain active management of third stage of labour (AMTSL) and its complications.",
            questionType = QuestionFormatType.LAQ,
            starCount = 0,
            originalStarMark = "",
            importanceLabel = "Additional Syllabus"
        )

        ExamMarksOption.entries.forEach { marksOpt ->
            val match = provider.resolveNoteWithDiagnostics(
                question = customQ,
                subjectName = "Obstetrics & Gynaecology",
                chapterTitle = "Normal Labour",
                marksOption = marksOpt
            )
            assertFalse(match.isDirectTopicMatch)
            assertEquals("custom_fallback", match.sourceEntryId)
            val note = match.note
            assertEquals(NoteGenerationStatus.READY_COMPLETE, note.generationStatus)
            assertTrue(note.level1Understand.isNotBlank())
            assertTrue(note.level2Learn.isNotBlank())
            assertTrue(note.sections.isNotEmpty())
            assertTrue(note.diagrams.isNotEmpty())
            assertTrue(note.diagrams.first().nodes.size >= 2)
            assertTrue(note.vivaPearls.isNotEmpty())
        }
    }
}
