package com.example

import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.local.MedAsDatabase
import com.example.domain.model.AnswerStatus
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage3SmartNotesTest {

    private val sampleQuestion = QuestionItem(
        id = "tm_ophth_1e_q_1",
        subjectId = "subj_ophth",
        chapterId = "tm_ophth_1e_ch_4",
        sourceType = QuestionSourceType.TM_ORIGINAL,
        originalText = "TRACHOMA- Define, WHO classification,C/F, complications, management- SAFE strategy.",
        questionType = QuestionFormatType.LAQ,
        starCount = 5,
        originalStarMark = "*****",
        importanceLabel = "Most Repeated (*****)",
        marksHint = "10M",
        remarks = null,
        categoryTags = listOf("LAQ", "High-Yield", "Definition", "Classification", "Clinical"),
        sourcePage = 3,
        orderIndex = 1,
        answerStatus = AnswerStatus.PENDING
    )

    @Test
    fun `smart note prompt adapts to marks and enforces 3 explanation levels without promising full marks`() {
        val prompt2M = SmartExamNoteGenerator.buildSmartNotePrompt(
            question = sampleQuestion,
            subjectName = "Ophthalmology",
            chapterTitle = "Diseases of Conjunctiva",
            marksOption = ExamMarksOption.TWO
        )
        val prompt10M = SmartExamNoteGenerator.buildSmartNotePrompt(
            question = sampleQuestion,
            subjectName = "Ophthalmology",
            chapterTitle = "Diseases of Conjunctiva",
            marksOption = ExamMarksOption.TEN
        )

        assertTrue(prompt2M.contains("2 Marks"))
        assertTrue(prompt10M.contains("10 Marks"))
        assertTrue(prompt10M.contains(sampleQuestion.originalText))
        assertTrue(prompt10M.contains("LEVEL 1"))
        assertTrue(prompt10M.contains("LEVEL 2"))
        assertTrue(prompt10M.contains("LEVEL 3"))
        assertTrue(prompt10M.contains("Do NOT promise guaranteed full marks"))
    }

    @Test
    fun `structured smart note JSON payload parses cleanly with diagrams tables and flowchart`() {
        val rawJson = """
            {
              "level1Understand": "Trachoma is a chronic contagious eye infection caused by Chlamydia trachomatis that scars the inner eyelid so eyelashes rub the cornea.",
              "level2Learn": "Repeated Chlamydia trachomatis serotypes A, B, Ba, C cause follicular conjunctivitis, Herbert pits, Arlt line scarring, trichiasis, and corneal opacity.",
              "examSections": [
                {
                  "heading": "Definition",
                  "summary": "Chronic keratoconjunctivitis caused by Chlamydia trachomatis serotypes A, B, Ba, and C.",
                  "bulletPoints": ["Leading infectious cause of preventable blindness worldwide"],
                  "keyTerms": ["Chlamydia trachomatis", "FISTO classification"]
                },
                {
                  "heading": "Management / Treatment (SAFE Strategy)",
                  "summary": "WHO-endorsed comprehensive control approach.",
                  "bulletPoints": [
                    "S: Surgery for trichiasis (bilamellar tarsal rotation)",
                    "A: Antibiotics (single-dose oral Azithromycin 20 mg/kg)",
                    "F: Facial cleanliness",
                    "E: Environmental improvement"
                  ],
                  "keyTerms": ["Azithromycin", "SAFE"]
                }
              ],
              "comparisonTables": [
                {
                  "title": "WHO FISTO Grading of Trachoma",
                  "columns": ["Grade", "Key Sign"],
                  "rows": [
                    ["TF", ">= 5 follicles (>= 0.5 mm) in upper tarsal conjunctiva"],
                    ["TI", "Pronounced inflammatory thickening obscuring >50% deep tarsal vessels"],
                    ["TS", "Presence of scarring (Arlt line)"],
                    ["TT", "At least one eyelash rubbing the eyeball"],
                    ["CO", "Easily visible corneal opacity over pupil"]
                  ]
                }
              ],
              "flowchart": {
                "title": "Pathogenesis of Blindness in Trachoma",
                "steps": [
                  {"label": "Repeated Infection", "detail": "Serotypes A-C via flies/fomites", "role": "PATHOLOGY"},
                  {"label": "Tarsal Scarring", "detail": "Arlt line & entropion", "role": "CLINICAL"},
                  {"label": "SAFE Intervention", "detail": "Surgery + Azithromycin + Hygiene", "role": "TREATMENT"}
                ]
              },
              "diagrams": [
                {
                  "title": "WHO FISTO Progression & SAFE Intervention",
                  "category": "Pathophysiology",
                  "caption": "Sequential progression from active follicular inflammation to cicatricial corneal blindness.",
                  "diagramType": "PATHOPHYSIOLOGY_CYCLE",
                  "nodes": [
                    {"id": "n1", "label": "TF / TI Active", "sublabel": "Tarsal follicles & papillae", "groupOrLayer": "Early Stage", "role": "PATHOLOGY"},
                    {"id": "n2", "label": "TS / TT Scarring", "sublabel": "Arlt line & trichiasis", "groupOrLayer": "Cicatricial Stage", "role": "CLINICAL"},
                    {"id": "n3", "label": "SAFE Control", "sublabel": "Azithromycin & tarsal rotation", "groupOrLayer": "Management", "role": "TREATMENT"}
                  ],
                  "edges": [
                    {"fromId": "n1", "toId": "n2", "arrowLabel": "Repeated reinfection"},
                    {"fromId": "n2", "toId": "n3", "arrowLabel": "Interrupt cycle"}
                  ],
                  "legendItems": ["Red: Active Infection", "Blue: Clinical Sequela", "Purple: SAFE Control"]
                }
              ],
              "vivaPearls": [
                "Herbert pits at the superior limbus are pathognomonic of healed trachoma.",
                "Azithromycin dose: 1 g single oral dose in adults; 20 mg/kg in children."
              ]
            }
        """.trimIndent()

        val parsed = SmartExamNoteGenerator(null).parseSmartNotePayload(rawJson)
        assertEquals(2, parsed.examSections.size)
        assertEquals(1, parsed.comparisonTables.size)
        assertEquals(5, parsed.comparisonTables.first().rows.size)
        assertNotNull(parsed.flowchart)
        assertEquals(3, parsed.flowchart!!.steps.size)
        assertEquals(1, parsed.diagrams.size)
        assertEquals(3, parsed.diagrams.first().nodes.size)
        assertEquals(2, parsed.vivaPearls.size)
    }

    @Test
    fun `database defines non-destructive migrations 1_2 and 2_3`() {
        assertEquals(1, MedAsDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, MedAsDatabase.MIGRATION_1_2.endVersion)
        assertEquals(2, MedAsDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, MedAsDatabase.MIGRATION_2_3.endVersion)
    }
}
