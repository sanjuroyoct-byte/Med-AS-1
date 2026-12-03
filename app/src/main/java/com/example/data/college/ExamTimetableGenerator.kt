package com.example.data.college

import com.example.domain.model.CollegeExamSubjectItem
import com.example.domain.model.CollegeSyllabusNodeItem
import com.example.domain.model.GeneratedExamStudyBlock
import com.example.domain.model.StudyPhaseType
import com.example.domain.model.SyllabusDifficulty
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates personalized day-by-day college examination timetables incorporating all 6 required phases:
 * 1. First-time study
 * 2. Concept understanding
 * 3. Notes preparation
 * 4. Question practice
 * 5. First revision
 * 6. Final revision
 *
 * Strictly includes ONLY verified/published official syllabus topics for the selected examination
 * unless [includeOutsideSyllabus] is explicitly enabled by the student.
 */
object ExamTimetableGenerator {

    fun generateTimetable(
        examSubjects: List<CollegeExamSubjectItem>,
        officialNodes: List<CollegeSyllabusNodeItem>,
        completedNodeIds: Set<String>,
        dailyStudyHours: Int,
        startEpochDay: Long,
        includeOutsideSyllabus: Boolean = false,
        extraNodes: List<CollegeSyllabusNodeItem> = emptyList()
    ): List<GeneratedExamStudyBlock> {
        val eligibleNodes = buildList {
            addAll(officialNodes.filter { it.published })
            if (includeOutsideSyllabus) {
                addAll(extraNodes)
            }
        }
        if (eligibleNodes.isEmpty()) return emptyList()

        val subjectDateById = examSubjects.associate { it.subjectId to it.examDateEpochDay }
        val fallbackEndDay = (examSubjects.maxOfOrNull { it.examDateEpochDay } ?: (startEpochDay + 14))
            .coerceAtLeast(startEpochDay + 1)

        val pendingNodes = eligibleNodes
            .filterNot { it.id in completedNodeIds }
            .sortedWith(
                compareBy<CollegeSyllabusNodeItem>(
                    { subjectDateById[it.subjectId] ?: fallbackEndDay },
                    { -it.difficulty.ordinal },
                    { it.orderIndex }
                )
            )

        if (pendingNodes.isEmpty()) return emptyList()

        val dailyBudgetMinutes = dailyStudyHours.coerceIn(1, 16) * 60
        val dayUsedMinutes = mutableMapOf<Long, Int>()
        val generated = mutableListOf<GeneratedExamStudyBlock>()

        fun allocateDay(preferredDay: Long, maxAllowedDay: Long, blockMinutes: Int): Long {
            val safeMax = max(startEpochDay, maxAllowedDay)
            var day = preferredDay.coerceIn(startEpochDay, safeMax)
            while (day <= safeMax) {
                val used = dayUsedMinutes[day] ?: 0
                if (used + blockMinutes <= dailyBudgetMinutes) {
                    dayUsedMinutes[day] = used + blockMinutes
                    return day
                }
                day++
            }
            // If every day up to exam date is at capacity, stack onto least-loaded day in window
            val leastLoaded = (startEpochDay..safeMax).minByOrNull { dayUsedMinutes[it] ?: 0 } ?: safeMax
            dayUsedMinutes[leastLoaded] = (dayUsedMinutes[leastLoaded] ?: 0) + blockMinutes
            return leastLoaded
        }

        // Phase 1..4 for every uncompleted syllabus topic + Phase 5 & 6 revision blocks before exam
        val pendingCount = pendingNodes.size
        val windowDaysBase = (fallbackEndDay - startEpochDay).coerceAtLeast(3L)

        pendingNodes.forEachIndexed { idx, node ->
            val examDate = (subjectDateById[node.subjectId] ?: fallbackEndDay).coerceAtLeast(startEpochDay + 1)
            val totalDays = (examDate - startEpochDay).coerceAtLeast(2L)
            val baseWeight = (node.estimatedMinutes * node.difficulty.weightMultiplier).roundToInt().coerceIn(20, 120)

            val studyEndOffset = ((totalDays * 0.65).roundToInt()).coerceAtLeast(1)
            val topicTargetStartDay = startEpochDay + ((idx.toLong() * studyEndOffset) / max(1, pendingCount))

            val phaseSpecs = listOf(
                Triple(StudyPhaseType.FIRST_TIME_STUDY, (baseWeight * 0.45f).roundToInt().coerceAtLeast(20), topicTargetStartDay),
                Triple(StudyPhaseType.CONCEPT_UNDERSTANDING, (baseWeight * 0.35f).roundToInt().coerceAtLeast(15), topicTargetStartDay),
                Triple(StudyPhaseType.NOTES_PREPARATION, (baseWeight * 0.30f).roundToInt().coerceAtLeast(15), topicTargetStartDay + 1),
                Triple(StudyPhaseType.QUESTION_PRACTICE, (baseWeight * 0.35f).roundToInt().coerceAtLeast(20), topicTargetStartDay + 2),
                Triple(StudyPhaseType.FIRST_REVISION, 25, (startEpochDay + (totalDays * 0.72).roundToInt()).coerceAtMost(examDate - 1)),
                Triple(StudyPhaseType.FINAL_REVISION, 20, (examDate - 1).coerceAtLeast(startEpochDay))
            )

            phaseSpecs.forEach { (phase, durationMin, idealDay) ->
                val assignedDay = allocateDay(
                    preferredDay = idealDay,
                    maxAllowedDay = (examDate - 1).coerceAtLeast(startEpochDay),
                    blockMinutes = durationMin
                )
                generated += GeneratedExamStudyBlock(
                    id = "${node.id}_${phase.name}",
                    nodeId = node.id,
                    subjectId = node.subjectId,
                    subjectName = node.subjectName,
                    chapterTitle = node.chapterTitle,
                    topicTitle = node.topicTitle,
                    phase = phase,
                    scheduledDateEpochDay = assignedDay,
                    durationMinutes = durationMin,
                    examDateEpochDay = examDate,
                    difficulty = node.difficulty,
                    isCompleted = false
                )
            }
        }

        // Also schedule First + Final revision blocks for already-completed topics so revision stays complete!
        val completedNodes = eligibleNodes.filter { it.id in completedNodeIds }
        completedNodes.forEach { node ->
            val examDate = (subjectDateById[node.subjectId] ?: (startEpochDay + windowDaysBase))
                .coerceAtLeast(startEpochDay + 1)
            val totalDays = (examDate - startEpochDay).coerceAtLeast(2L)
            val rev1Day = allocateDay(
                preferredDay = startEpochDay + (totalDays * 0.70).roundToInt(),
                maxAllowedDay = (examDate - 1).coerceAtLeast(startEpochDay),
                blockMinutes = 25
            )
            val finalDay = allocateDay(
                preferredDay = (examDate - 1).coerceAtLeast(startEpochDay),
                maxAllowedDay = (examDate - 1).coerceAtLeast(startEpochDay),
                blockMinutes = 20
            )
            generated += GeneratedExamStudyBlock(
                id = "${node.id}_${StudyPhaseType.FIRST_REVISION.name}",
                nodeId = node.id,
                subjectId = node.subjectId,
                subjectName = node.subjectName,
                chapterTitle = node.chapterTitle,
                topicTitle = node.topicTitle,
                phase = StudyPhaseType.FIRST_REVISION,
                scheduledDateEpochDay = rev1Day,
                durationMinutes = 25,
                examDateEpochDay = examDate,
                difficulty = node.difficulty,
                isCompleted = false
            )
            generated += GeneratedExamStudyBlock(
                id = "${node.id}_${StudyPhaseType.FINAL_REVISION.name}",
                nodeId = node.id,
                subjectId = node.subjectId,
                subjectName = node.subjectName,
                chapterTitle = node.chapterTitle,
                topicTitle = node.topicTitle,
                phase = StudyPhaseType.FINAL_REVISION,
                scheduledDateEpochDay = finalDay,
                durationMinutes = 20,
                examDateEpochDay = examDate,
                difficulty = node.difficulty,
                isCompleted = false
            )
        }

        return generated.sortedWith(
            compareBy<GeneratedExamStudyBlock>(
                { it.scheduledDateEpochDay },
                { it.phase.ordinal },
                { it.subjectName }
            )
        )
    }

    /**
     * Reschedules incomplete overdue study blocks onto [newStartEpochDay]..examDate-1 cleanly.
     */
    fun rescheduleIncompleteBlocks(
        blocks: List<GeneratedExamStudyBlock>,
        newStartEpochDay: Long,
        dailyStudyHours: Int
    ): List<GeneratedExamStudyBlock> {
        val budget = dailyStudyHours.coerceIn(1, 16) * 60
        val dayLoad = mutableMapOf<Long, Int>()
        blocks.filter { it.isCompleted || it.scheduledDateEpochDay >= newStartEpochDay }.forEach {
            dayLoad[it.scheduledDateEpochDay] = (dayLoad[it.scheduledDateEpochDay] ?: 0) + it.durationMinutes
        }

        return blocks.map { block ->
            if (block.isCompleted || block.scheduledDateEpochDay >= newStartEpochDay) {
                block
            } else {
                val maxDay = (block.examDateEpochDay - 1).coerceAtLeast(newStartEpochDay)
                var candidate = newStartEpochDay
                while (candidate < maxDay && (dayLoad[candidate] ?: 0) + block.durationMinutes > budget) {
                    candidate++
                }
                dayLoad[candidate] = (dayLoad[candidate] ?: 0) + block.durationMinutes
                block.copy(scheduledDateEpochDay = candidate)
            }
        }.sortedWith(compareBy({ it.scheduledDateEpochDay }, { it.phase.ordinal }))
    }
}
