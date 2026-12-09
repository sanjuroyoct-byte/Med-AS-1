package com.example

import com.example.domain.checklist.ChecklistPriority
import com.example.domain.checklist.ChecklistQuestionType
import com.example.domain.checklist.QuestionChecklistBank
import com.example.ui.checklist.ChecklistFilter
import com.example.ui.checklist.QuestionChecklistAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionChecklistTest {

    @Test
    fun exactSubjectSubtopicAndQuestionCountsArePreserved() {
        val subjects = QuestionChecklistBank.subjects
        assertEquals(4, subjects.size)

        assertEquals("1. ENT – EAR", subjects[0].title)
        assertEquals("2. PSM", subjects[1].title)
        assertEquals("3. OPHTHALMOLOGY", subjects[2].title)
        assertEquals("4. FMT", subjects[3].title)

        // Subtopic counts per subject
        assertEquals(3, subjects[0].subtopics.size) // ENT A, B, C
        assertEquals(4, subjects[1].subtopics.size) // PSM A, B, C, D
        assertEquals(2, subjects[2].subtopics.size) // Ophthalmology A, B
        assertEquals(5, subjects[3].subtopics.size) // FMT A, B, C, D, E

        // Exact question counts per subject
        assertEquals(84, subjects[0].allQuestions.size)
        assertEquals(119, subjects[1].allQuestions.size)
        assertEquals(52, subjects[2].allQuestions.size)
        assertEquals(105, subjects[3].allQuestions.size)
        assertEquals(360, QuestionChecklistBank.allQuestions.size)

        // Every question ID must be globally unique and stable
        val allIds = QuestionChecklistBank.allQuestions.map { it.id }
        assertEquals(360, allIds.toSet().size)
    }

    @Test
    fun exactWordingPriorityMarksAndSubtopicNotesMatchSource() {
        val entA = QuestionChecklistBank.subjects[0].subtopics[0]
        assertEquals("A", entA.code)
        assertEquals(
            "Classify hearing loss; conductive hearing loss (causes, audiological tests, management).",
            entA.questions.first().text
        )
        assertEquals(ChecklistQuestionType.LAQ, entA.questions.first().type)
        assertEquals(ChecklistPriority.MOST_REPEATED, entA.questions.first().priority)

        // PSM B editorial note
        val psmB = QuestionChecklistBank.subjects[1].subtopics[1]
        assertNotNull(psmB.note)
        assertEquals(
            "Note: Measures of central tendency, dispersion, sampling and charts are biostatistics and not in this list. Do them only if time remains.",
            psmB.note
        )

        // Ophthalmology A editorial note
        val ophthA = QuestionChecklistBank.subjects[2].subtopics[0]
        assertNotNull(ophthA.note)
        assertTrue(ophthA.note!!.contains("Asthenopia"))

        // FMT B minor topic [-] badge (THOTA 1994)
        val fmtB = QuestionChecklistBank.subjects[3].subtopics[1]
        val thota = fmtB.questions.firstOrNull {
            it.text == "THOTA 1994 (not in the bank; read from your textbook)."
        }
        assertNotNull(thota)
        assertEquals(ChecklistPriority.MINOR_TOPIC, thota!!.priority)
        assertEquals("[-]", thota.priority.badgeText)
        assertEquals(ChecklistQuestionType.VSAQ, thota.type)

        // Check LAQ -> SAQ -> VSAQ ordering within every subtopic
        QuestionChecklistBank.subjects.flatMap { it.subtopics }.forEach { subtopic ->
            val typeRanks = subtopic.questions.map {
                when (it.type) {
                    ChecklistQuestionType.LAQ -> 0
                    ChecklistQuestionType.SAQ -> 1
                    ChecklistQuestionType.VSAQ -> 2
                }
            }
            assertEquals(
                "Type order should strictly follow LAQ -> SAQ -> VSAQ in ${subtopic.id}",
                typeRanks.sorted(),
                typeRanks
            )
        }
    }

    @Test
    fun progressCalculationAndFiltersWorkForTickAndUntick() {
        val entQuestions = QuestionChecklistBank.subjects[0].allQuestions
        val firstTenIds = entQuestions.take(10).map { it.id }.toSet()

        // Tick 10 ENT questions
        val stats10 = QuestionChecklistAnalytics.computeStats(entQuestions, firstTenIds)
        assertEquals(10, stats10.completed)
        assertEquals(84, stats10.total)
        assertEquals(74, stats10.pending)
        assertEquals(12, stats10.percent) // 10/84 = 11.9% -> 12%

        // Untick 2 questions for revision
        val afterUntick = firstTenIds - entQuestions[0].id - entQuestions[1].id
        val stats8 = QuestionChecklistAnalytics.computeStats(entQuestions, afterUntick)
        assertEquals(8, stats8.completed)
        assertEquals(76, stats8.pending)

        // Filters
        val allFiltered = QuestionChecklistAnalytics.filterQuestions(
            entQuestions, afterUntick, ChecklistFilter.ALL, ""
        )
        val pendingFiltered = QuestionChecklistAnalytics.filterQuestions(
            entQuestions, afterUntick, ChecklistFilter.PENDING, ""
        )
        val completedFiltered = QuestionChecklistAnalytics.filterQuestions(
            entQuestions, afterUntick, ChecklistFilter.COMPLETED, ""
        )
        val highPriorityFiltered = QuestionChecklistAnalytics.filterQuestions(
            entQuestions, afterUntick, ChecklistFilter.HIGH_PRIORITY, ""
        )

        assertEquals(84, allFiltered.size)
        assertEquals(76, pendingFiltered.size)
        assertEquals(8, completedFiltered.size)
        assertTrue(highPriorityFiltered.isNotEmpty())
        assertTrue(highPriorityFiltered.all { it.priority == ChecklistPriority.MOST_REPEATED })
        assertFalse(highPriorityFiltered.any { it.priority != ChecklistPriority.MOST_REPEATED })

        // Search filter preserves exact matching
        val searchMatches = QuestionChecklistAnalytics.filterQuestions(
            QuestionChecklistBank.allQuestions,
            afterUntick,
            ChecklistFilter.ALL,
            "Gradenigo"
        )
        assertEquals(1, searchMatches.size)
        assertEquals("Gradenigo's syndrome.", searchMatches.first().text)
    }
}
