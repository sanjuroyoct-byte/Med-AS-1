package com.example

import com.example.data.college.ExamTimetableGenerator
import com.example.data.college.SyllabusImportParser
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminRoleType
import com.example.domain.model.AiHandwritingEvaluation
import com.example.domain.model.CollegeExamSubjectItem
import com.example.domain.model.CollegeSyllabusNodeItem
import com.example.domain.model.HandwrittenSubmissionStatus
import com.example.domain.model.HumanAnswerEvaluation
import com.example.domain.model.StudyPhaseType
import com.example.domain.model.SyllabusDifficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollegeExamModuleTest {

    @Test
    fun timetableGeneratorCoversAllSixPhasesAndRespectsOfficialSyllabus() {
        val today = 20_500L
        val subjects = listOf(
            CollegeExamSubjectItem(
                id = "psm",
                collegeId = "col_asram",
                examId = "exam_1",
                subjectId = "psm",
                subjectName = "Community Medicine",
                examDateEpochDay = today + 12,
                published = true,
                verified = true
            )
        )
        val officialNodes = listOf(
            CollegeSyllabusNodeItem(
                id = "n1",
                collegeId = "col_asram",
                examId = "exam_1",
                subjectId = "psm",
                subjectName = "Community Medicine",
                chapterTitle = "Epidemiology",
                topicTitle = "Randomized Controlled Trials",
                difficulty = SyllabusDifficulty.HIGH_YIELD,
                estimatedMinutes = 60,
                published = true,
                verified = true
            ),
            CollegeSyllabusNodeItem(
                id = "n_draft",
                collegeId = "col_asram",
                examId = "exam_1",
                subjectId = "psm",
                subjectName = "Community Medicine",
                chapterTitle = "Unpublished Draft",
                topicTitle = "Should Not Appear",
                published = false
            )
        )
        val outsideNodes = listOf(
            CollegeSyllabusNodeItem(
                id = "n_outside",
                collegeId = "col_asram",
                examId = "exam_other",
                subjectId = "ent",
                subjectName = "ENT",
                chapterTitle = "Ear",
                topicTitle = "CSOM",
                published = true
            )
        )

        val blocksOfficialOnly = ExamTimetableGenerator.generateTimetable(
            examSubjects = subjects,
            officialNodes = officialNodes,
            completedNodeIds = emptySet(),
            dailyStudyHours = 3,
            startEpochDay = today,
            includeOutsideSyllabus = false,
            extraNodes = outsideNodes
        )

        val phasesPresent = blocksOfficialOnly.map { it.phase }.toSet()
        assertEquals(StudyPhaseType.entries.toSet(), phasesPresent)
        assertTrue(blocksOfficialOnly.none { it.nodeId == "n_draft" })
        assertTrue(blocksOfficialOnly.none { it.nodeId == "n_outside" })

        val blocksWithOutside = ExamTimetableGenerator.generateTimetable(
            examSubjects = subjects,
            officialNodes = officialNodes,
            completedNodeIds = emptySet(),
            dailyStudyHours = 3,
            startEpochDay = today,
            includeOutsideSyllabus = true,
            extraNodes = outsideNodes
        )
        assertTrue(blocksWithOutside.any { it.nodeId == "n_outside" })
    }

    @Test
    fun timetableRescheduleMovesIncompleteOverdueBlocksOnly() {
        val today = 20_500L
        val subjects = listOf(
            CollegeExamSubjectItem(
                id = "psm",
                collegeId = "col_1",
                examId = "exam_1",
                subjectId = "psm",
                subjectName = "Community Medicine",
                examDateEpochDay = today + 10,
                published = true
            )
        )
        val nodes = listOf(
            CollegeSyllabusNodeItem(
                id = "n1",
                collegeId = "col_1",
                examId = "exam_1",
                subjectId = "psm",
                subjectName = "Community Medicine",
                chapterTitle = "Screening",
                topicTitle = "Sensitivity & Specificity",
                published = true
            )
        )
        val initial = ExamTimetableGenerator.generateTimetable(
            examSubjects = subjects,
            officialNodes = nodes,
            completedNodeIds = emptySet(),
            dailyStudyHours = 4,
            startEpochDay = today
        ).mapIndexed { idx, block ->
            if (idx == 0) block.copy(isCompleted = true) else block
        }

        val rescheduled = ExamTimetableGenerator.rescheduleIncompleteBlocks(
            blocks = initial,
            newStartEpochDay = today + 3,
            dailyStudyHours = 4
        )

        val first = rescheduled.first { it.id == initial.first().id }
        assertTrue(first.isCompleted)
        assertEquals(initial.first().scheduledDateEpochDay, first.scheduledDateEpochDay)
        rescheduled.filter { !it.isCompleted }.forEach { block ->
            assertTrue(block.scheduledDateEpochDay >= today + 3)
        }
    }

    @Test
    fun verbatimSyllabusParserNeverInventsTopicsAndPreservesExactWording() {
        val rawText = """
            UNIT 1: General Epidemiology
            - Concepts of disease causation -> Web of causation
            - Case-control vs Cohort studies *
              Odds ratio calculation
            UNIT 2: Maternal and Child Health
            - Antenatal care visits and high-risk pregnancy screening
        """.trimIndent()

        val parsed = SyllabusImportParser.parseVerbatimTopicList(rawText)
        assertEquals(3, parsed.size)
        assertEquals("UNIT 1: General Epidemiology", parsed[0].chapterTitle)
        assertEquals("Concepts of disease causation", parsed[0].topicTitle)
        assertEquals("Web of causation", parsed[0].subtopicTitle)
        assertEquals("Case-control vs Cohort studies *", parsed[1].topicTitle)
        assertEquals("Odds ratio calculation", parsed[1].subtopicTitle)
        assertEquals(SyllabusDifficulty.HIGH_YIELD.name, parsed[1].difficulty)
        assertEquals("UNIT 2: Maternal and Child Health", parsed[2].chapterTitle)
        assertEquals("Antenatal care visits and high-risk pregnancy screening", parsed[2].topicTitle)
    }

    @Test
    fun adminRbacHelperAndAiVsHumanEvaluationSeparationHoldInvariants() {
        val superAdmin = AdminAccessState(
            uid = "u_super",
            isAdmin = true,
            role = AdminRoleType.SUPER_ADMIN,
            assignedCollegeIds = emptyList()
        )
        val collegeAdmin = AdminAccessState(
            uid = "u_col",
            isAdmin = true,
            role = AdminRoleType.COLLEGE_ADMIN,
            assignedCollegeIds = listOf("col_a")
        )
        val student = AdminAccessState(uid = "u_stu", isAdmin = false, role = null)

        assertTrue(superAdmin.canManageCollege("col_any"))
        assertTrue(collegeAdmin.canManageCollege("col_a"))
        assertFalse(collegeAdmin.canManageCollege("col_b"))
        assertFalse(student.canManageCollege("col_a"))

        val ai = AiHandwritingEvaluation(isSuggestionOnly = true, suggestedIndicativeScore = 82)
        val human = HumanAnswerEvaluation(awardedMarks = 8, maxMarks = 10, evaluatorUid = "eval_1")
        assertTrue(ai.isSuggestionOnly)
        assertEquals(8, human.awardedMarks)
        assertEquals(10, human.maxMarks)
        assertEquals(HandwrittenSubmissionStatus.EVALUATED, HandwrittenSubmissionStatus.fromRaw("EVALUATED"))
    }
}
