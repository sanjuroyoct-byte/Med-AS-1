package com.example.data.analytics

import com.example.data.academic.AcademicDateUtils
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.ClinicalCaseProgressEntity
import com.example.data.local.DailyScheduleTopicEntity
import com.example.data.local.FlashcardEntity
import com.example.data.local.NeetPgMockAttemptEntity
import com.example.data.local.NeetPgQuestionAttemptEntity
import com.example.data.local.PharmaMasteryEntity
import com.example.data.local.SmartExamNoteEntity
import com.example.data.local.SpotterAttemptEntity
import com.example.data.local.StudySessionLogEntity
import com.example.data.local.TimedExamAttemptEntity
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentKind
import com.example.domain.model.CoverageOverview
import com.example.domain.model.Stage4StudySummary
import com.example.domain.model.StudentPreferences
import com.example.domain.model.Subject
import com.example.ui.components.DailyHoursBarDatum
import com.example.ui.components.SubjectBarDatum
import com.example.ui.components.TrendPointDatum
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class RecommendationTarget {
    FLASHCARDS,
    PLANNER,
    HIGH_YIELD_QBANK,
    NEET_PG,
    CLINICAL_CASES,
    SPOTTERS,
    PHARMACOLOGY,
    OFFLINE_PACKS
}

data class StudyRecommendation(
    val id: String,
    val title: String,
    val reason: String,
    val priorityLabel: String,
    val target: RecommendationTarget,
    val subjectId: String? = null
)

data class RecentActivityItem(
    val id: String,
    val title: String,
    val category: String,
    val detail: String,
    val timestampMs: Long
)

data class TopicAccuracyStat(
    val topicName: String,
    val subjectName: String,
    val attempted: Int,
    val correct: Int,
    val accuracyPercent: Int
)

data class TestHistoryEntry(
    val id: String,
    val title: String,
    val kindLabel: String,
    val scoreText: String,
    val percent: Int,
    val durationLabel: String,
    val completedAtEpochMs: Long
)

data class MedAsAnalyticsSnapshot(
    val overallReadinessPercent: Int,
    val theoryCompletionPercent: Int,
    val highYieldCompletionPercent: Int,
    val neetPgAccuracyPercent: Int,
    val neetPgAttemptedCount: Int,
    val clinicalCasesCompleted: Int,
    val spotterAccuracyPercent: Int,
    val pharmaMasteredCount: Int,
    val revisionCompletionPercent: Int,
    val todayStudiedMinutes: Int,
    val weeklyStudiedMinutes: Int,
    val subjectBars: List<SubjectBarDatum>,
    val strongAreas: List<String>,
    val weakAreas: List<String>,
    val topicAccuracy: List<TopicAccuracyStat>,
    val scoreTrend: List<TrendPointDatum>,
    val weeklyHoursBars: List<DailyHoursBarDatum>,
    val testHistory: List<TestHistoryEntry>,
    val recommendations: List<StudyRecommendation>,
    val recentActivities: List<RecentActivityItem>,
    val dailyScheduleCompletionPercent: Int = 0,
    val weeklyScheduleCompletionPercent: Int = 0,
    val overallScheduleCompletionPercent: Int = 0,
    val averagePublishedExamPercent: Int = 0,
    val publishedAssessmentsCount: Int = 0,
    val scoreTrendDeltaPercent: Int = 0,
    val examinationReadinessLabel: String = "Developing",
    val repeatedMistakes: List<String> = emptyList(),
    val publishedSubjectScores: List<SubjectBarDatum> = emptyList()
)

object AnalyticsAggregator {

    private val analyticsJson = Json { ignoreUnknownKeys = true; isLenient = true }

    fun compute(
        preferences: StudentPreferences,
        subjects: List<Subject>,
        coverage: CoverageOverview,
        stage4Summary: Stage4StudySummary,
        flashcards: List<FlashcardEntity>,
        theoryMocks: List<TimedExamAttemptEntity>,
        neetPgAttempts: List<NeetPgQuestionAttemptEntity>,
        neetPgMocks: List<NeetPgMockAttemptEntity>,
        clinicalProgress: List<ClinicalCaseProgressEntity>,
        spotterAttempts: List<SpotterAttemptEntity>,
        pharmaMastery: List<PharmaMasteryEntity>,
        studyLogs: List<StudySessionLogEntity>,
        recentNotes: List<SmartExamNoteEntity>,
        nowMs: Long = System.currentTimeMillis(),
        scheduleTopics: List<DailyScheduleTopicEntity> = emptyList(),
        publishedAssessments: List<AssessmentSubmissionEntity> = emptyList()
    ): MedAsAnalyticsSnapshot {
        val totalQ = coverage.totalImportedQuestions.coerceAtLeast(1)
        val theoryCompletionPct = ((coverage.completedAnswers * 100f) / totalQ).roundToInt().coerceIn(0, 100)
        val hyTotal = coverage.highYieldTotal.coerceAtLeast(1)
        val highYieldPct = ((coverage.highYieldCompleted * 100f) / hyTotal).roundToInt().coerceIn(0, 100)

        val neetAttempted = neetPgAttempts.size
        val neetCorrect = neetPgAttempts.count { it.isCorrect }
        val neetAccPct = if (neetAttempted > 0) ((neetCorrect * 100f) / neetAttempted).roundToInt() else 0

        val spotterAttempted = spotterAttempts.size
        val spotterCorrect = spotterAttempts.count { it.isCorrect }
        val spotterAccPct = if (spotterAttempted > 0) ((spotterCorrect * 100f) / spotterAttempted).roundToInt() else 0

        val clinicalCompleted = clinicalProgress.count { it.isCompleted }
        val pharmaMastered = pharmaMastery.count { it.isMastered }

        val masteredCards = flashcards.count { it.repetitions > 0 }
        val totalCards = flashcards.size.coerceAtLeast(1)
        val revisionTotalItems = stage4Summary.revisionBookCount + flashcards.size + stage4Summary.totalVivaStations
        val revisionDoneItems = stage4Summary.revisionBookCount + masteredCards + stage4Summary.masteredVivaStations
        val revisionPct = if (revisionTotalItems > 0) {
            ((revisionDoneItems * 100f) / revisionTotalItems).roundToInt().coerceIn(0, 100)
        } else 0

        // Composite Academic Readiness (balanced across theory, high-yield, revision/viva, PG accuracy)
        val mockAvgPct = computeAverageTestPercent(theoryMocks, neetPgMocks)
        val readiness = (
            theoryCompletionPct * 0.30f +
                highYieldPct * 0.25f +
                revisionPct * 0.20f +
                (if (neetAttempted > 0) neetAccPct else mockAvgPct) * 0.25f
            ).roundToInt().coerceIn(0, 100)

        // Subject performance combining question completion + NEET-PG accuracy
        val neetBySubject = neetPgAttempts.groupBy { it.subjectName.lowercase(Locale.ROOT) }
        val subjectBars = subjects.map { subj ->
            val qTotal = subj.questionCount
            val qPct = if (qTotal > 0) ((subj.completedCount * 100f) / qTotal).roundToInt() else 0
            val matchingPg = neetBySubject.entries
                .filter { (key, _) ->
                    subj.name.lowercase(Locale.ROOT).contains(key) ||
                        key.contains(subj.shortCode.lowercase(Locale.ROOT)) ||
                        key.contains(subj.name.lowercase(Locale.ROOT))
                }
                .flatMap { it.value }
            val pgPct = if (matchingPg.isNotEmpty()) {
                ((matchingPg.count { it.isCorrect } * 100f) / matchingPg.size).roundToInt()
            } else null

            val combinedPct = when {
                qTotal > 0 && pgPct != null -> ((qPct * 0.55f) + (pgPct * 0.45f)).roundToInt()
                qTotal > 0 -> qPct
                pgPct != null -> pgPct
                else -> 0
            }
            val detail = buildString {
                if (qTotal > 0) append("${subj.completedCount}/$qTotal Qs")
                if (pgPct != null) {
                    if (isNotEmpty()) append(" • ")
                    append("$pgPct% MCQ")
                }
                if (isEmpty()) append("${subj.topicCount} topics")
            }
            SubjectBarDatum(
                shortCode = subj.shortCode,
                label = subj.name,
                percent = combinedPct,
                detailText = detail
            )
        }

        // Also include NEET-PG subjects with attempts that aren't in the active year's list
        val activeNamesLower = subjects.map { it.name.lowercase(Locale.ROOT) }
        val extraPgBars = neetPgAttempts
            .groupBy { it.subjectName }
            .filter { (subjName, _) ->
                activeNamesLower.none { it.contains(subjName.lowercase(Locale.ROOT)) }
            }
            .map { (subjName, list) ->
                val acc = ((list.count { it.isCorrect } * 100f) / list.size).roundToInt()
                SubjectBarDatum(
                    shortCode = subjName.take(4).uppercase(Locale.ROOT),
                    label = subjName,
                    percent = acc,
                    detailText = "${list.count { it.isCorrect }}/${list.size} MCQs"
                )
            }

        val allBars = (subjectBars + extraPgBars).sortedByDescending { it.percent }
        val nonZeroBars = allBars.filter { it.percent > 0 }
        val strongAreas = nonZeroBars
            .filter { it.percent >= 65 }
            .take(3)
            .map { "${it.label} (${it.percent}%)" }
        val weakAreas = allBars
            .sortedBy { it.percent }
            .filter { it.percent < 50 }
            .take(3)
            .map { "${it.label} (${it.percent}%)" }

        // Topic accuracy breakdown
        val topicAccuracy = neetPgAttempts
            .groupBy { it.topicTag.ifBlank { it.subjectName } to it.subjectName }
            .map { (key, rows) ->
                val corr = rows.count { it.isCorrect }
                TopicAccuracyStat(
                    topicName = key.first,
                    subjectName = key.second,
                    attempted = rows.size,
                    correct = corr,
                    accuracyPercent = ((corr * 100f) / rows.size).roundToInt()
                )
            }
            .sortedByDescending { it.attempted }

        // Test History & Trajectory
        val dateFormat = SimpleDateFormat("dd MMM", Locale.getDefault())
        val theoryEntries = theoryMocks.map { m ->
            val pct = if (m.totalMarks > 0) ((m.scoredMarks * 100f) / m.totalMarks).roundToInt() else 0
            TestHistoryEntry(
                id = m.id,
                title = m.title,
                kindLabel = "Theory Mock",
                scoreText = "${m.scoredMarks}/${m.totalMarks} Marks",
                percent = pct.coerceIn(0, 100),
                durationLabel = "${m.durationMinutes} min",
                completedAtEpochMs = m.completedAtEpochMs
            )
        }
        val pgEntries = neetPgMocks.map { m ->
            val pct = if (m.maxMarks > 0) ((m.scoreMarks * 100f) / m.maxMarks).roundToInt() else 0
            TestHistoryEntry(
                id = m.id,
                title = m.modeTitle,
                kindLabel = "NEET-PG +4/-1",
                scoreText = "${m.scoreMarks}/${m.maxMarks} (${m.correctCount}/${m.totalQuestions})",
                percent = pct.coerceIn(0, 100),
                durationLabel = "${m.durationMinutes} min",
                completedAtEpochMs = m.completedAtEpochMs
            )
        }
        // Published Daily Theory Tests & Formal Examinations (official approved marks only)
        val officialPublished = publishedAssessments.filter { it.isPublishedToStudent }
        val officialEntries = officialPublished.map { sub ->
            val marks = sub.finalApprovedMarks ?: 0.0
            val max = sub.maxMarks.coerceAtLeast(1).toDouble()
            val pct = ((marks * 100.0) / max).roundToInt().coerceIn(0, 100)
            val kind = if (sub.assessmentKind == AssessmentKind.FORMAL_EXAM.name) "Formal Exam" else "Daily Theory Test"
            TestHistoryEntry(
                id = sub.id,
                title = sub.assessmentTitle,
                kindLabel = kind,
                scoreText = "${"%.1f".format(marks).removeSuffix(".0")}/${sub.maxMarks} Approved",
                percent = pct,
                durationLabel = sub.subjectName,
                completedAtEpochMs = sub.submittedAtEpochMs ?: sub.startedAtEpochMs
            )
        }

        val allHistory = (officialEntries + theoryEntries + pgEntries).sortedByDescending { it.completedAtEpochMs }
        val trendPoints = allHistory
            .take(8)
            .reversed()
            .mapIndexed { idx, entry ->
                val shortLabel = runCatching { dateFormat.format(Date(entry.completedAtEpochMs)) }
                    .getOrDefault("T${idx + 1}")
                TrendPointDatum(label = shortLabel, percent = entry.percent)
            }

        val trendDelta = if (trendPoints.size >= 2) {
            trendPoints.last().percent - trendPoints.first().percent
        } else 0

        val avgPublishedExamPct = if (officialEntries.isNotEmpty()) {
            officialEntries.map { it.percent }.average().roundToInt().coerceIn(0, 100)
        } else 0

        val publishedSubjectBars = officialPublished
            .groupBy { it.subjectName.ifBlank { "General MBBS" } }
            .map { (subj, subs) ->
                val avg = subs.map { sub ->
                    val m = sub.finalApprovedMarks ?: 0.0
                    ((m * 100.0) / sub.maxMarks.coerceAtLeast(1).toDouble()).coerceIn(0.0, 100.0)
                }.average().roundToInt()
                SubjectBarDatum(
                    shortCode = subj.take(4).uppercase(Locale.ROOT),
                    label = subj,
                    percent = avg,
                    detailText = "${subs.size} graded"
                )
            }.sortedByDescending { it.percent }

        // Repeated mistakes aggregated from missingPoints & incorrectStatements in published assessments
        val mistakeFreq = mutableMapOf<String, Int>()
        officialPublished.forEach { sub ->
            val rawAi = sub.aiEvaluationJson ?: return@forEach
            val report = runCatching {
                analyticsJson.decodeFromString(AssessmentAiEvaluationReport.serializer(), rawAi)
            }.getOrNull() ?: return@forEach
            report.questionEvaluations.forEach { qe ->
                (qe.missingPoints + qe.incorrectStatements).forEach { pt ->
                    val normalized = pt.trim().take(120)
                    if (normalized.isNotBlank()) {
                        mistakeFreq[normalized] = (mistakeFreq[normalized] ?: 0) + 1
                    }
                }
            }
        }
        val repeatedMistakes = mistakeFreq.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (text, count) -> if (count > 1) "$text (${count}x)" else text }

        // Schedule completion percentages (Daily, Weekly, Overall)
        val localTodayDay = AcademicDateUtils.todayEpochDay(nowMs)
        val todaySched = scheduleTopics.filter { it.scheduledDateEpochDay == localTodayDay }
        val dailySchedPct = if (todaySched.isEmpty()) 0 else {
            ((todaySched.count { it.status == "COMPLETED" } * 100.0) / todaySched.size).roundToInt()
        }
        val weekSched = scheduleTopics.filter { it.scheduledDateEpochDay in (localTodayDay - 6)..localTodayDay }
        val weeklySchedPct = if (weekSched.isEmpty()) 0 else {
            ((weekSched.count { it.status == "COMPLETED" } * 100.0) / weekSched.size).roundToInt()
        }
        val overallSchedPct = if (scheduleTopics.isEmpty()) 0 else {
            ((scheduleTopics.count { it.status == "COMPLETED" } * 100.0) / scheduleTopics.size).roundToInt()
        }

        val combinedReadiness = if (officialEntries.isNotEmpty() || scheduleTopics.isNotEmpty()) {
            (
                readiness * 0.45f +
                    (if (officialEntries.isNotEmpty()) avgPublishedExamPct else readiness) * 0.35f +
                    (if (scheduleTopics.isNotEmpty()) overallSchedPct else readiness) * 0.20f
                ).roundToInt().coerceIn(0, 100)
        } else readiness

        val readinessLabel = when {
            combinedReadiness >= 75 -> "Examination Ready"
            combinedReadiness >= 50 -> "Steady Progress"
            combinedReadiness >= 25 -> "Developing"
            else -> "Needs Focused Revision"
        }

        // Daily & 7-Day Study Hours
        val todayEpochDay = nowMs / 86_400_000L
        val todayStudiedMins = studyLogs
            .filter { it.loggedDateEpochDay == todayEpochDay }
            .sumOf { it.durationMinutes }
        val weeklyStudiedMins = studyLogs
            .filter { it.loggedDateEpochDay >= todayEpochDay - 6 }
            .sumOf { it.durationMinutes }

        val dayLabelFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val minsByDay = studyLogs.groupBy { it.loggedDateEpochDay }
        val weeklyHoursBars = (6 downTo 0).map { offset ->
            val epochDay = todayEpochDay - offset
            val cal = Calendar.getInstance().apply {
                timeInMillis = epochDay * 86_400_000L + 43_200_000L
            }
            val label = dayLabelFmt.format(cal.time).take(3)
            val mins = minsByDay[epochDay]?.sumOf { it.durationMinutes } ?: 0
            DailyHoursBarDatum(dayLabel = label, hours = mins / 60f)
        }

        val recommendations = StudyRecommendationEngine.buildRecommendations(
            preferences = preferences,
            coverage = coverage,
            stage4Summary = stage4Summary,
            subjects = subjects,
            neetAccPct = neetAccPct,
            neetAttempted = neetAttempted,
            clinicalCompleted = clinicalCompleted,
            spotterAttempted = spotterAttempted,
            pharmaMastered = pharmaMastered,
            todayStudiedMins = todayStudiedMins
        )

        val activities = buildRecentActivity(
            recentNotes = recentNotes,
            studyLogs = studyLogs,
            testHistory = allHistory,
            clinicalProgress = clinicalProgress,
            spotterAttempts = spotterAttempts
        )

        return MedAsAnalyticsSnapshot(
            overallReadinessPercent = combinedReadiness,
            theoryCompletionPercent = theoryCompletionPct,
            highYieldCompletionPercent = highYieldPct,
            neetPgAccuracyPercent = neetAccPct,
            neetPgAttemptedCount = neetAttempted,
            clinicalCasesCompleted = clinicalCompleted,
            spotterAccuracyPercent = spotterAccPct,
            pharmaMasteredCount = pharmaMastered,
            revisionCompletionPercent = revisionPct,
            todayStudiedMinutes = todayStudiedMins,
            weeklyStudiedMinutes = weeklyStudiedMins,
            subjectBars = allBars,
            strongAreas = strongAreas,
            weakAreas = weakAreas,
            topicAccuracy = topicAccuracy,
            scoreTrend = trendPoints,
            weeklyHoursBars = weeklyHoursBars,
            testHistory = allHistory,
            recommendations = recommendations,
            recentActivities = activities,
            dailyScheduleCompletionPercent = dailySchedPct,
            weeklyScheduleCompletionPercent = weeklySchedPct,
            overallScheduleCompletionPercent = overallSchedPct,
            averagePublishedExamPercent = avgPublishedExamPct,
            publishedAssessmentsCount = officialEntries.size,
            scoreTrendDeltaPercent = trendDelta,
            examinationReadinessLabel = readinessLabel,
            repeatedMistakes = repeatedMistakes,
            publishedSubjectScores = publishedSubjectBars
        )
    }

    private fun computeAverageTestPercent(
        theoryMocks: List<TimedExamAttemptEntity>,
        neetPgMocks: List<NeetPgMockAttemptEntity>
    ): Int {
        val scores = mutableListOf<Int>()
        theoryMocks.forEach { if (it.totalMarks > 0) scores.add(((it.scoredMarks * 100f) / it.totalMarks).roundToInt()) }
        neetPgMocks.forEach { if (it.maxMarks > 0) scores.add(((it.scoreMarks * 100f) / it.maxMarks).roundToInt()) }
        return if (scores.isEmpty()) 0 else scores.average().roundToInt().coerceIn(0, 100)
    }

    private fun buildRecentActivity(
        recentNotes: List<SmartExamNoteEntity>,
        studyLogs: List<StudySessionLogEntity>,
        testHistory: List<TestHistoryEntry>,
        clinicalProgress: List<ClinicalCaseProgressEntity>,
        spotterAttempts: List<SpotterAttemptEntity>
    ): List<RecentActivityItem> {
        val list = mutableListOf<RecentActivityItem>()
        recentNotes.take(4).forEach { n ->
            list.add(
                RecentActivityItem(
                    id = "note_${n.id}",
                    title = n.originalQuestion.ifBlank { "Smart Note (${n.marks}M)" },
                    category = n.subjectName.ifBlank { "Smart Note" },
                    detail = "${n.marks}M ${if (n.isVerified) "• Verified" else "• Cached"}",
                    timestampMs = n.generatedAtEpochMs
                )
            )
        }
        studyLogs.take(4).forEach { log ->
            list.add(
                RecentActivityItem(
                    id = "log_${log.id}",
                    title = "${log.subjectName} (${log.moduleType.replace('_', ' ')})",
                    category = "Study Session",
                    detail = "${log.durationMinutes} min logged",
                    timestampMs = log.createdAtEpochMs
                )
            )
        }
        testHistory.take(4).forEach { t ->
            list.add(
                RecentActivityItem(
                    id = "test_${t.id}",
                    title = t.title,
                    category = t.kindLabel,
                    detail = "${t.scoreText} (${t.percent}%)",
                    timestampMs = t.completedAtEpochMs
                )
            )
        }
        clinicalProgress.take(3).forEach { c ->
            list.add(
                RecentActivityItem(
                    id = "case_${c.caseId}",
                    title = "Clinical Case • ${c.subjectName}",
                    category = "Case Simulation",
                    detail = if (c.isCompleted) "Completed • ${c.scorePercent}%" else "In progress • Step ${c.currentStep + 1}",
                    timestampMs = c.updatedAtEpochMs
                )
            )
        }
        spotterAttempts.take(3).forEach { s ->
            list.add(
                RecentActivityItem(
                    id = "spotter_${s.spotterId}",
                    title = "Medical Spotter (${s.category})",
                    category = "Image ID",
                    detail = if (s.isCorrect) "Identified correctly" else "Needs review",
                    timestampMs = s.attemptedAtEpochMs
                )
            )
        }
        return list.sortedByDescending { it.timestampMs }.take(8)
    }
}

object StudyRecommendationEngine {

    fun buildRecommendations(
        preferences: StudentPreferences,
        coverage: CoverageOverview,
        stage4Summary: Stage4StudySummary,
        subjects: List<Subject>,
        neetAccPct: Int,
        neetAttempted: Int,
        clinicalCompleted: Int,
        spotterAttempted: Int,
        pharmaMastered: Int,
        todayStudiedMins: Int
    ): List<StudyRecommendation> {
        val recs = mutableListOf<StudyRecommendation>()

        if (stage4Summary.dueFlashcards > 0) {
            recs.add(
                StudyRecommendation(
                    id = "rec_due_flashcards",
                    title = "Clear ${stage4Summary.dueFlashcards} Due SM-2 Flashcard(s)",
                    reason = "Active spaced-repetition reviews prevent memory decay before internal/university exams.",
                    priorityLabel = "Due Today",
                    target = RecommendationTarget.FLASHCARDS
                )
            )
        }

        val weakestSubject = subjects
            .filter { it.questionCount > 0 }
            .minByOrNull { if (it.questionCount == 0) 1f else it.completedCount.toFloat() / it.questionCount }
        if (weakestSubject != null && weakestSubject.completedCount < weakestSubject.questionCount) {
            val pct = ((weakestSubject.completedCount * 100f) / weakestSubject.questionCount).roundToInt()
            recs.add(
                StudyRecommendation(
                    id = "rec_weak_subject_${weakestSubject.id}",
                    title = "Boost ${weakestSubject.name} ($pct% complete)",
                    reason = "${weakestSubject.highYieldCount} 5★+ high-yield TM questions available with instant offline notes.",
                    priorityLabel = "Weak Area",
                    target = RecommendationTarget.HIGH_YIELD_QBANK,
                    subjectId = weakestSubject.id
                )
            )
        }

        if (neetAttempted == 0 || neetAccPct < 65) {
            recs.add(
                StudyRecommendation(
                    id = "rec_neet_pg",
                    title = if (neetAttempted == 0) "Start NEET-PG Clinical MCQ Block" else "Improve NEET-PG Accuracy ($neetAccPct%)",
                    reason = "Solve clinical vignette MCQs with +4/-1 exam scoring and high-yield explanation pearls.",
                    priorityLabel = "PG Prep",
                    target = RecommendationTarget.NEET_PG
                )
            )
        }

        if (clinicalCompleted == 0) {
            recs.add(
                StudyRecommendation(
                    id = "rec_clinical_case",
                    title = "Attempt a Stepwise Clinical Case Simulation",
                    reason = "Practice bedside history, vitals, investigations, and emergency management decisions.",
                    priorityLabel = "Ward & OSCE",
                    target = RecommendationTarget.CLINICAL_CASES
                )
            )
        }

        if (spotterAttempted < 3) {
            recs.add(
                StudyRecommendation(
                    id = "rec_spotters",
                    title = "Drill ECG, CXR & CT Brain Spotters",
                    reason = "Visual spotters frequently appear in practical OSCEs and image-based NEET-PG questions.",
                    priorityLabel = "Image ID",
                    target = RecommendationTarget.SPOTTERS
                )
            )
        }

        if (pharmaMastered < 5) {
            recs.add(
                StudyRecommendation(
                    id = "rec_pharma",
                    title = "Revise High-Yield Pharmacology Antidotes & MOA",
                    reason = "Quick active-recall cards for autonomic, cardiovascular, antimicrobial, and emergency drugs.",
                    priorityLabel = "Rapid Recall",
                    target = RecommendationTarget.PHARMACOLOGY
                )
            )
        }

        val targetMins = preferences.dailyTargetHours * 60
        if (todayStudiedMins < targetMins && stage4Summary.todayPendingTasks > 0) {
            recs.add(
                StudyRecommendation(
                    id = "rec_planner",
                    title = "Complete ${stage4Summary.todayPendingTasks} Planned Study Task(s)",
                    reason = "Logged ${todayStudiedMins / 60}h ${todayStudiedMins % 60}m today against your ${preferences.dailyTargetHours}h daily target.",
                    priorityLabel = "Daily Target",
                    target = RecommendationTarget.PLANNER
                )
            )
        }

        if (coverage.pendingAnswers > 0 && recs.size < 4) {
            recs.add(
                StudyRecommendation(
                    id = "rec_offline_pack",
                    title = "Download Subject Notes for Offline Study",
                    reason = "Pre-cache full 3-level Smart Exam Notes for uninterrupted study without internet.",
                    priorityLabel = "Offline Ready",
                    target = RecommendationTarget.OFFLINE_PACKS
                )
            )
        }

        return recs.take(4)
    }
}
