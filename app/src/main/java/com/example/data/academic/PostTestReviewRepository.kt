package com.example.data.academic

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AcademicAssessmentDao
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.EvaluationVersionEntity
import com.example.data.local.MistakeNotebookEntryEntity
import com.example.data.local.ParentLinkingDao
import com.example.data.local.PostTestReviewDao
import com.example.domain.model.AdminEvaluationReview
import com.example.domain.model.AdminQuestionMarkOverride
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.EvaluationVersionAction
import com.example.domain.model.EvaluationVersionRecord
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.MistakeMasteryStatus
import com.example.domain.model.MistakeNotebookEntry
import com.example.domain.model.MistakeRetryAttempt
import com.example.domain.model.ParentStudentLinkStatus
import com.example.domain.model.PostTestPerformanceAnalysis
import com.example.domain.model.PostTestReviewBundle
import com.example.domain.model.PostTestScoreTrendPoint
import com.example.domain.model.StudentQuestionAnswer
import com.example.domain.model.SubjectPublishedAverage
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.domain.model.TopicWeaknessSummary
import com.example.domain.model.UploadedSheetPage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToInt

class PostTestReviewRepository(
    private val context: Context?,
    private val academicDao: AcademicAssessmentDao,
    private val postTestDao: PostTestReviewDao,
    private val parentDao: ParentLinkingDao,
    private val enableCloudSync: Boolean = true
) {
    private val appContext: Context? = context?.applicationContext

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val db: FirebaseFirestore? by lazy {
        val ctx = appContext
        if (!enableCloudSync || ctx == null) null
        else runCatching {
            FirebaseFirestore.getInstance(ctx.getString(R.string.firestore_database_id))
        }.getOrNull()
    }

    private val auth: FirebaseAuth? by lazy {
        if (!enableCloudSync) null else runCatching { Firebase.auth }.getOrNull()
    }

    // =========================================================================
    // ROLE-ENFORCED PUBLISHED SUBMISSIONS STREAMS
    // =========================================================================

    fun observePublishedSubmissionsForStudent(studentUid: String): Flow<List<AssessmentSubmission>> {
        return academicDao.observeSubmissionsForStudent(studentUid).map { list ->
            list.map { it.toDomain() }
                .filter { it.studentUid == studentUid && it.isPublishedToStudent && it.status == SubmissionWorkflowStatus.PUBLISHED }
                .sortedByDescending { it.publishedAtEpochMs ?: it.submittedAtEpochMs ?: it.startedAtEpochMs }
        }
    }

    fun observePublishedSubmissionsForParent(
        parentUid: String,
        studentUid: String
    ): Flow<List<AssessmentSubmission>> {
        return combine(
            parentDao.observeActiveLinksForParent(parentUid),
            academicDao.observeSubmissionsForStudent(studentUid)
        ) { links, submissions ->
            val hasActiveLink = links.any {
                it.parentUid == parentUid &&
                    it.studentUid == studentUid &&
                    ParentStudentLinkStatus.fromCode(it.status) == ParentStudentLinkStatus.ACTIVE
            }
            if (!hasActiveLink) {
                emptyList()
            } else {
                submissions.map { it.toDomain() }
                    .filter { it.studentUid == studentUid && it.isPublishedToStudent && it.status == SubmissionWorkflowStatus.PUBLISHED }
                    .map { it.sanitizedForParent() }
                    .sortedByDescending { it.publishedAtEpochMs ?: it.submittedAtEpochMs ?: it.startedAtEpochMs }
            }
        }
    }

    suspend fun loadPublishedReviewBundleForStudent(
        studentUid: String,
        submissionId: String
    ): Result<PostTestReviewBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = academicDao.getSubmissionByIdSync(submissionId)
                ?: throw IllegalArgumentException("Submission not found.")
            val sub = entity.toDomain()
            if (sub.studentUid != studentUid) {
                throw SecurityException("Access denied: students may only inspect their own test submissions.")
            }
            if (!sub.isPublishedToStudent || sub.status != SubmissionWorkflowStatus.PUBLISHED) {
                throw SecurityException("This evaluation has not been approved and published by the Administrator yet.")
            }
            val (questions, passingMarks) = loadQuestionsAndPassingMarks(sub)
            syncMistakesForPublishedSubmissionInternal(sub, questions)
            val mistakes = postTestDao.getMistakesForStudentSync(studentUid)
                .filter { it.submissionId == submissionId }
                .map { it.toDomain() }

            PostTestReviewBundle(
                submission = sub,
                questions = questions,
                passingMarks = passingMarks,
                mistakeEntries = mistakes,
                evaluationVersions = emptyList(),
                isReadOnlyParentMode = false
            )
        }
    }

    suspend fun loadPublishedReviewBundleForParent(
        parentUid: String,
        studentUid: String,
        submissionId: String
    ): Result<PostTestReviewBundle> = withContext(Dispatchers.IO) {
        runCatching {
            requireActiveParentLink(parentUid, studentUid)
            val entity = academicDao.getSubmissionByIdSync(submissionId)
                ?: throw IllegalArgumentException("Published result not found.")
            val sub = entity.toDomain()
            if (sub.studentUid != studentUid) {
                throw SecurityException("Access denied: parents may only view their actively linked child's records.")
            }
            if (!sub.isPublishedToStudent || sub.status != SubmissionWorkflowStatus.PUBLISHED) {
                throw SecurityException("Unpublished or provisional AI evaluations are never accessible to parents.")
            }
            val (questions, passingMarks) = loadQuestionsAndPassingMarks(sub)
            syncMistakesForPublishedSubmissionInternal(sub, questions)
            val mistakes = postTestDao.getMistakesForStudentSync(studentUid)
                .filter { it.submissionId == submissionId }
                .map { it.toDomain() }

            PostTestReviewBundle(
                submission = sub.sanitizedForParent(),
                questions = questions,
                passingMarks = passingMarks,
                mistakeEntries = mistakes,
                evaluationVersions = emptyList(),
                isReadOnlyParentMode = true
            )
        }
    }

    // =========================================================================
    // EVALUATION VERSION HISTORY (ADMIN ONLY)
    // =========================================================================

    fun observeEvaluationVersionsForAdmin(
        submissionId: String,
        isAdmin: Boolean
    ): Flow<List<EvaluationVersionRecord>> {
        if (!isAdmin) return kotlinx.coroutines.flow.flowOf(emptyList())
        return postTestDao.observeVersionsForSubmission(submissionId).map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getEvaluationVersionsForAdminSync(
        submissionId: String,
        isAdmin: Boolean
    ): Result<List<EvaluationVersionRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isAdmin) {
                throw SecurityException("Only Administrators may inspect evaluation version history.")
            }
            postTestDao.getVersionsForSubmissionSync(submissionId).map { it.toDomain() }
        }
    }

    // =========================================================================
    // MISTAKE NOTEBOOK, WRONG-QUESTION RETRY & REVISION TRACKING
    // =========================================================================

    fun observeMistakeNotebookForStudent(studentUid: String): Flow<List<MistakeNotebookEntry>> {
        return postTestDao.observeMistakesForStudent(studentUid).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeMistakeNotebookForParent(
        parentUid: String,
        studentUid: String
    ): Flow<List<MistakeNotebookEntry>> {
        return combine(
            parentDao.observeActiveLinksForParent(parentUid),
            postTestDao.observeMistakesForStudent(studentUid),
            academicDao.observeSubmissionsForStudent(studentUid)
        ) { links, mistakes, submissions ->
            val hasActiveLink = links.any {
                it.parentUid == parentUid &&
                    it.studentUid == studentUid &&
                    ParentStudentLinkStatus.fromCode(it.status) == ParentStudentLinkStatus.ACTIVE
            }
            if (!hasActiveLink) {
                emptyList()
            } else {
                val publishedIds = submissions
                    .filter { it.isPublishedToStudent && it.status == SubmissionWorkflowStatus.PUBLISHED.name }
                    .map { it.id }
                    .toSet()
                mistakes.filter { it.submissionId in publishedIds }.map { it.toDomain() }
            }
        }
    }

    suspend fun syncMistakesForPublishedSubmission(
        submissionId: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val sub = academicDao.getSubmissionByIdSync(submissionId)?.toDomain()
                ?: throw IllegalArgumentException("Submission not found.")
            if (!sub.isPublishedToStudent || sub.status != SubmissionWorkflowStatus.PUBLISHED) {
                return@runCatching 0
            }
            val (questions, _) = loadQuestionsAndPassingMarks(sub)
            syncMistakesForPublishedSubmissionInternal(sub, questions)
        }
    }

    suspend fun submitMistakeRetryAttempt(
        actorUid: String,
        actorRole: MedAsUserRole,
        entryId: String,
        retryAnswerText: String,
        coveredMissingPoints: List<String>,
        reflectionNote: String = "",
        markMastered: Boolean = false
    ): Result<MistakeNotebookEntry> = withContext(Dispatchers.IO) {
        runCatching {
            if (actorRole == MedAsUserRole.PARENT) {
                throw SecurityException("Parent/Guardian accounts are strictly read-only and cannot submit question retries.")
            }
            val existing = postTestDao.getMistakeByIdSync(entryId)?.toDomain()
                ?: throw IllegalArgumentException("Mistake notebook entry not found.")
            if (existing.studentUid != actorUid) {
                throw SecurityException("Access denied: students may only retry their own mistake notebook entries.")
            }
            val cleanRetry = retryAnswerText.trim()
            if (cleanRetry.length < 10) {
                throw IllegalArgumentException("Write a meaningful medical retry response (at least 10 characters) before submitting.")
            }

            val now = System.currentTimeMillis()
            val expectedPointsCount = (existing.missingPoints.size + existing.incorrectStatements.size + existing.contradictions.size).coerceAtLeast(1)
            val coveredDistinct = coveredMissingPoints.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val checklistPct = ((coveredDistinct.size * 100.0) / expectedPointsCount).roundToInt().coerceIn(0, 100)

            val attempt = MistakeRetryAttempt(
                attemptId = "retry_${now}_${UUID.randomUUID().toString().take(6)}",
                attemptedAtEpochMs = now,
                retryAnswerText = cleanRetry,
                coveredMissingPoints = coveredDistinct,
                selfChecklistPercent = checklistPct,
                reflectionNote = reflectionNote.trim()
            )
            val updatedAttempts = existing.retryAttempts + attempt
            val nextStatus = when {
                markMastered || checklistPct >= 100 -> MistakeMasteryStatus.MASTERED
                else -> MistakeMasteryStatus.IN_REVISION
            }
            val updated = existing.copy(
                retryAttempts = updatedAttempts,
                revisionCount = existing.revisionCount + 1,
                masteryStatus = nextStatus,
                lastRevisedAtEpochMs = now,
                updatedAtEpochMs = now,
                synced = false
            )
            val entity = updated.toEntity()
            postTestDao.upsertMistakeEntry(entity)
            pushMistakeToCloud(entity)
            updated
        }
    }

    suspend fun updateMistakeRevisionTracking(
        actorUid: String,
        actorRole: MedAsUserRole,
        entryId: String,
        masteryStatus: MistakeMasteryStatus,
        personalNotes: String,
        incrementRevision: Boolean = true
    ): Result<MistakeNotebookEntry> = withContext(Dispatchers.IO) {
        runCatching {
            if (actorRole == MedAsUserRole.PARENT) {
                throw SecurityException("Parent/Guardian accounts are strictly read-only and cannot modify revision tracking.")
            }
            val existing = postTestDao.getMistakeByIdSync(entryId)?.toDomain()
                ?: throw IllegalArgumentException("Mistake notebook entry not found.")
            if (existing.studentUid != actorUid) {
                throw SecurityException("Access denied: students may only update their own mistake notebook entries.")
            }
            val now = System.currentTimeMillis()
            val updated = existing.copy(
                masteryStatus = masteryStatus,
                personalRevisionNotes = personalNotes.trim(),
                revisionCount = if (incrementRevision) existing.revisionCount + 1 else existing.revisionCount,
                lastRevisedAtEpochMs = now,
                updatedAtEpochMs = now,
                synced = false
            )
            val entity = updated.toEntity()
            postTestDao.upsertMistakeEntry(entity)
            pushMistakeToCloud(entity)
            updated
        }
    }

    // =========================================================================
    // PUBLISHED PERFORMANCE & TOPIC-WISE WEAKNESS ANALYSIS
    // =========================================================================

    fun computePerformanceAnalysis(
        publishedSubmissions: List<AssessmentSubmission>,
        mistakeEntries: List<MistakeNotebookEntry>
    ): PostTestPerformanceAnalysis {
        // Strictly guarantee only PUBLISHED submissions are analyzed
        val published = publishedSubmissions
            .filter { it.isPublishedToStudent && it.status == SubmissionWorkflowStatus.PUBLISHED }
            .sortedBy { it.publishedAtEpochMs ?: it.submittedAtEpochMs ?: it.startedAtEpochMs }

        if (published.isEmpty()) {
            return PostTestPerformanceAnalysis(
                improvementReportSummary = "No administrator-published test results yet. Performance trends and topic-wise weakness analysis will appear automatically once your first evaluated test is officially published."
            )
        }

        val scoreTrend = published.map { sub ->
            val awarded = sub.finalApprovedMarks ?: sub.adminReview?.totalFinalMarks ?: 0.0
            val pct = ((awarded / sub.maxMarks.coerceAtLeast(1).toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
            PostTestScoreTrendPoint(
                submissionId = sub.id,
                title = sub.assessmentTitle,
                subjectName = sub.subjectName,
                dateLabel = AcademicDateUtils.formatEpochDay(sub.scheduledDateEpochDay, "dd MMM"),
                scheduledDateEpochDay = sub.scheduledDateEpochDay,
                scorePercent = pct,
                awardedMarks = awarded,
                maxMarks = sub.maxMarks,
                assessmentKind = sub.assessmentKind
            )
        }

        val overallAvg = scoreTrend.map { it.scorePercent }.average().roundToInt()
        val dailyAvg = scoreTrend.filter { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST }
            .takeIf { it.isNotEmpty() }?.map { it.scorePercent }?.average()?.roundToInt()
        val formalAvg = scoreTrend.filter { it.assessmentKind == AssessmentKind.FORMAL_EXAM }
            .takeIf { it.isNotEmpty() }?.map { it.scorePercent }?.average()?.roundToInt()

        val improvementDelta = if (scoreTrend.size >= 2) {
            val mid = scoreTrend.size / 2
            val firstHalf = scoreTrend.take(mid).map { it.scorePercent }.average()
            val secondHalf = scoreTrend.drop(mid).map { it.scorePercent }.average()
            (secondHalf - firstHalf).roundToInt()
        } else null

        val subjectAverages = scoreTrend.groupBy { it.subjectName.ifBlank { "MBBS Theory" } }
            .map { (subj, points) ->
                val avg = points.map { it.scorePercent }.average().roundToInt()
                val delta = if (points.size >= 2) points.last().scorePercent - points.first().scorePercent else null
                SubjectPublishedAverage(
                    subjectName = subj,
                    publishedTestsCount = points.size,
                    averagePercent = avg,
                    latestPercent = points.last().scorePercent,
                    trendDeltaPercent = delta
                )
            }
            .sortedBy { it.averagePercent }

        // Topic-wise weakness aggregation from mistake entries & published question evaluations
        val publishedIds = published.map { it.id }.toSet()
        val scopedMistakes = mistakeEntries.filter { it.submissionId in publishedIds }

        val topicGroups = scopedMistakes.groupBy {
            val topic = it.topicTitle.ifBlank { it.chapterTitle.ifBlank { it.questionText.take(55) } }
            it.subjectName to topic
        }
        val topicWeaknesses = topicGroups.map { (key, items) ->
            val avgPct = items.map { it.scorePercent }.average().roundToInt()
            val missed = items.sumOf { it.missingPoints.size }
            val factual = items.sumOf { it.incorrectStatements.size }
            val contradictions = items.sumOf { it.contradictions.size }
            val action = when {
                factual > 0 || contradictions > 0 ->
                    "Correct factual misconceptions and verify standard textbook mechanisms before re-attempting."
                missed >= 3 ->
                    "Memorize structured rubric headings and write a timed retry covering all missing concepts."
                else ->
                    "Review model answer structure and practice concise exam presentation."
            }
            TopicWeaknessSummary(
                subjectName = key.first,
                topicTitle = key.second,
                questionsEvaluated = items.size,
                averagePercent = avgPct,
                missedPointsCount = missed,
                factualErrorsCount = factual,
                contradictionsCount = contradictions,
                recommendedAction = action
            )
        }.sortedWith(compareBy<TopicWeaknessSummary> { it.averagePercent }.thenByDescending { it.factualErrorsCount + it.missedPointsCount })
            .take(10)

        var totalMissing = 0
        var totalFactual = 0
        var totalContradictions = 0
        published.forEach { sub ->
            sub.aiEvaluation?.questionEvaluations?.forEach { qe ->
                totalMissing += qe.missingPoints.size
                totalFactual += qe.incorrectStatements.size
                totalContradictions += qe.contradictions.size
            }
        }

        val activeMistakes = scopedMistakes.count { it.masteryStatus != MistakeMasteryStatus.MASTERED }
        val masteredMistakes = scopedMistakes.count { it.masteryStatus == MistakeMasteryStatus.MASTERED }

        val trendText = when {
            improvementDelta == null -> "Baseline established from ${published.size} published evaluation(s)."
            improvementDelta >= 5 -> "Strong upward progress (+$improvementDelta% across recent published evaluations)."
            improvementDelta <= -5 -> "Recent dip of $improvementDelta% detected — focused revision on flagged weak topics recommended."
            else -> "Consistent performance (${if (improvementDelta >= 0) "+$improvementDelta%" else "$improvementDelta%"} variance across published tests)."
        }
        val weakestSubject = subjectAverages.firstOrNull()
        val summary = buildString {
            append("Overall Published Average: $overallAvg% across ${published.size} approved test(s). ")
            append(trendText)
            if (weakestSubject != null && weakestSubject.averagePercent < 70) {
                append(" Highest-priority subject: ${weakestSubject.subjectName} (${weakestSubject.averagePercent}% avg).")
            }
        }

        val actions = buildList {
            topicWeaknesses.take(3).forEach { tw ->
                add("Revise ${tw.subjectName} — ${tw.topicTitle} (${tw.averagePercent}% avg; ${tw.missedPointsCount} missing pts, ${tw.factualErrorsCount} factual errors).")
            }
            if (activeMistakes > 0) {
                add("Complete wrong-question retries for $activeMistakes active Mistake Notebook item(s) ($masteredMistakes mastered so far).")
            }
            if (totalContradictions > 0) {
                add("Review $totalContradictions contradictory statement(s) highlighted in question-wise explanations.")
            }
            if (isEmpty()) {
                add("Maintain current exam answer presentation and continue spaced revision of high-yield rubric checklists.")
            }
        }

        return PostTestPerformanceAnalysis(
            publishedCount = published.size,
            overallAveragePercent = overallAvg,
            dailyTestAveragePercent = dailyAvg,
            formalExamAveragePercent = formalAvg,
            improvementDeltaPercent = improvementDelta,
            scoreTrend = scoreTrend,
            subjectAverages = subjectAverages,
            topicWeaknesses = topicWeaknesses,
            totalMissingConcepts = totalMissing,
            totalFactualErrors = totalFactual,
            totalContradictions = totalContradictions,
            activeMistakesCount = activeMistakes,
            masteredMistakesCount = masteredMistakes,
            improvementReportSummary = summary,
            recommendedActions = actions
        )
    }

    // =========================================================================
    // INTERNAL HELPERS & CLOUD SYNC
    // =========================================================================

    private suspend fun requireActiveParentLink(parentUid: String, studentUid: String) {
        val link = parentDao.getLinkForPairSync(parentUid, studentUid)
        if (link == null || ParentStudentLinkStatus.fromCode(link.status) != ParentStudentLinkStatus.ACTIVE) {
            throw SecurityException("Access denied: no active authorized guardian link exists for student $studentUid.")
        }
    }

    private suspend fun loadQuestionsAndPassingMarks(sub: AssessmentSubmission): Pair<List<AssessmentQuestion>, Int> {
        return when (sub.assessmentKind) {
            AssessmentKind.DAILY_THEORY_TEST -> {
                val test = academicDao.getDailyTestByIdSync(sub.assessmentId)
                val qs = test?.questionsJson?.let {
                    runCatching { json.decodeFromString(ListSerializer(AssessmentQuestion.serializer()), it) }.getOrDefault(emptyList())
                }.orEmpty()
                val pass = test?.passingMarks ?: (sub.maxMarks / 2).coerceAtLeast(1)
                qs to pass
            }
            AssessmentKind.FORMAL_EXAM -> {
                val exam = academicDao.getFormalExamByIdSync(sub.assessmentId)
                val qs = exam?.questionsJson?.let {
                    runCatching { json.decodeFromString(ListSerializer(AssessmentQuestion.serializer()), it) }.getOrDefault(emptyList())
                }.orEmpty()
                val pass = exam?.passingMarks ?: (sub.maxMarks / 2).coerceAtLeast(1)
                qs to pass
            }
        }
    }

    private suspend fun syncMistakesForPublishedSubmissionInternal(
        sub: AssessmentSubmission,
        questions: List<AssessmentQuestion>
    ): Int {
        if (!sub.isPublishedToStudent || sub.status != SubmissionWorkflowStatus.PUBLISHED) return 0
        val aiById = sub.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
        val overrideById = sub.adminReview?.questionOverrides?.associateBy { it.questionId }.orEmpty()
        val answerById = sub.answers.associateBy { it.questionId }
        val now = System.currentTimeMillis()
        var count = 0

        questions.forEach { q ->
            val qAi = aiById[q.id]
            val qOv = overrideById[q.id]
            val awarded = qOv?.finalApprovedMarks ?: qAi?.aiMarksAwarded ?: 0.0
            val maxM = q.maxMarks.toDouble().coerceAtLeast(1.0)
            val hasMistakes = awarded < maxM ||
                !qAi?.missingPoints.isNullOrEmpty() ||
                !qAi?.incorrectStatements.isNullOrEmpty() ||
                !qAi?.contradictions.isNullOrEmpty()
            if (!hasMistakes) return@forEach

            val existing = postTestDao.getMistakeByKeySync(sub.studentUid, sub.id, q.id)
            val entryId = existing?.entryId ?: "mst_${sub.id}_${q.id}".replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
            val submittedText = buildString {
                val typed = answerById[q.id]?.typedAnswer?.trim().orEmpty()
                if (typed.isNotBlank()) append(typed)
                val ocr = qAi?.extractedHandwrittenText?.trim().orEmpty()
                if (ocr.isNotBlank()) {
                    if (isNotBlank()) append("\n\n[Handwritten OCR]\n")
                    append(ocr)
                }
            }

            val updatedEntity = MistakeNotebookEntryEntity(
                entryId = entryId,
                studentUid = sub.studentUid,
                submissionId = sub.id,
                assessmentKind = sub.assessmentKind.name,
                assessmentTitle = sub.assessmentTitle,
                subjectName = q.subjectName.ifBlank { sub.subjectName },
                chapterTitle = q.chapterTitle,
                topicTitle = q.topicTitle.ifBlank { q.chapterTitle },
                questionId = q.id,
                questionText = q.questionText,
                maxMarks = maxM,
                awardedMarks = awarded,
                originalSubmittedAnswer = submittedText,
                correctPointsJson = json.encodeToString(ListSerializer(String.serializer()), qAi?.correctPoints.orEmpty()),
                missingPointsJson = json.encodeToString(ListSerializer(String.serializer()), qAi?.missingPoints.orEmpty()),
                incorrectStatementsJson = json.encodeToString(ListSerializer(String.serializer()), qAi?.incorrectStatements.orEmpty()),
                contradictionsJson = json.encodeToString(ListSerializer(String.serializer()), qAi?.contradictions.orEmpty()),
                detailedExplanation = qAi?.detailedExplanation?.ifBlank { qAi.deductionExplanation }.orEmpty(),
                modelAnswer = qAi?.modelAnswer?.ifBlank { q.modelAnswer } ?: q.modelAnswer,
                textbookReference = qAi?.textbookReference?.ifBlank { q.textbookReference } ?: q.textbookReference,
                improvementSuggestionsJson = json.encodeToString(ListSerializer(String.serializer()), qAi?.improvementSuggestions.orEmpty()),
                masteryStatus = existing?.masteryStatus ?: MistakeMasteryStatus.NEEDS_REVISION.name,
                revisionCount = existing?.revisionCount ?: 0,
                retryAttemptsJson = existing?.retryAttemptsJson ?: "[]",
                personalRevisionNotes = existing?.personalRevisionNotes ?: "",
                lastRevisedAtEpochMs = existing?.lastRevisedAtEpochMs,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now,
                synced = false
            )
            postTestDao.upsertMistakeEntry(updatedEntity)
            count++
        }
        return count
    }

    /**
     * Strictly removes provisional AI mark figures before returning a published submission to a Parent.
     * Parents see ONLY admin-approved final marks, original answer papers, and official explanations.
     */
    private fun AssessmentSubmission.sanitizedForParent(): AssessmentSubmission {
        val sanitizedReview = adminReview?.copy(
            questionOverrides = adminReview.questionOverrides.map { ov ->
                ov.copy(aiProvisionalMarks = ov.finalApprovedMarks)
            }
        )
        val approvedByQ = sanitizedReview?.questionOverrides?.associate { it.questionId to it.finalApprovedMarks }.orEmpty()
        val sanitizedAi = aiEvaluation?.copy(
            isProvisional = false,
            totalAiMarks = finalApprovedMarks ?: sanitizedReview?.totalFinalMarks ?: 0.0,
            evaluationEngineNote = "Admin-Approved & Published Academic Evaluation",
            questionEvaluations = aiEvaluation.questionEvaluations.map { qe ->
                qe.copy(aiMarksAwarded = approvedByQ[qe.questionId] ?: qe.aiMarksAwarded)
            }
        )
        return copy(
            aiProvisionalMarks = null,
            adminReview = sanitizedReview,
            aiEvaluation = sanitizedAi
        )
    }

    private suspend fun pushMistakeToCloud(entity: MistakeNotebookEntryEntity) {
        val firestore = db ?: return
        val signedUid = auth?.currentUser?.uid ?: return
        if (signedUid != entity.studentUid) return
        runCatching {
            val ref = firestore.collection("student_mistake_notebook").document(entity.entryId)
            val data = mapOf(
                "entryId" to entity.entryId,
                "studentUid" to entity.studentUid,
                "submissionId" to entity.submissionId,
                "assessmentKind" to entity.assessmentKind,
                "assessmentTitle" to entity.assessmentTitle,
                "subjectName" to entity.subjectName,
                "chapterTitle" to entity.chapterTitle,
                "topicTitle" to entity.topicTitle,
                "questionId" to entity.questionId,
                "questionText" to entity.questionText,
                "maxMarks" to entity.maxMarks,
                "awardedMarks" to entity.awardedMarks,
                "masteryStatus" to entity.masteryStatus,
                "revisionCount" to entity.revisionCount,
                "retryAttemptsJson" to entity.retryAttemptsJson,
                "personalRevisionNotes" to entity.personalRevisionNotes,
                "lastRevisedAtEpochMs" to entity.lastRevisedAtEpochMs,
                "updatedAtEpochMs" to entity.updatedAtEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(data, SetOptions.merge()).await()
            postTestDao.markMistakeSynced(entity.entryId)
        }.onFailure {
            Log.w(TAG, "Deferred mistake notebook sync for ${entity.entryId}: ${it.message}")
        }
    }

    private fun AssessmentSubmissionEntity.toDomain(): AssessmentSubmission = AssessmentSubmission(
        id = id,
        assessmentKind = AssessmentKind.fromRaw(assessmentKind),
        assessmentId = assessmentId,
        assessmentTitle = assessmentTitle,
        subjectName = subjectName,
        scheduledDateEpochDay = scheduledDateEpochDay,
        studentUid = studentUid,
        studentName = studentName,
        attemptNumber = attemptNumber,
        status = SubmissionWorkflowStatus.fromRaw(status),
        startedAtEpochMs = startedAtEpochMs,
        submittedAtEpochMs = submittedAtEpochMs,
        receiptCode = receiptCode,
        answers = runCatching { json.decodeFromString(ListSerializer(StudentQuestionAnswer.serializer()), answersJson) }.getOrDefault(emptyList()),
        uploadedSheets = runCatching { json.decodeFromString(ListSerializer(UploadedSheetPage.serializer()), uploadedSheetsJson) }.getOrDefault(emptyList()),
        aiEvaluation = aiEvaluationJson?.let { runCatching { json.decodeFromString(AssessmentAiEvaluationReport.serializer(), it) }.getOrNull() },
        adminReview = adminReviewJson?.let { runCatching { json.decodeFromString(AdminEvaluationReview.serializer(), it) }.getOrNull() },
        maxMarks = maxMarks,
        aiProvisionalMarks = aiProvisionalMarks,
        finalApprovedMarks = finalApprovedMarks,
        isPublishedToStudent = isPublishedToStudent,
        originalSubmissionChecksum = originalSubmissionChecksum,
        evaluationVersion = evaluationVersion,
        publishedAtEpochMs = publishedAtEpochMs,
        synced = synced
    )

    private fun EvaluationVersionEntity.toDomain(): EvaluationVersionRecord = EvaluationVersionRecord(
        versionId = versionId,
        submissionId = submissionId,
        versionNumber = versionNumber,
        action = EvaluationVersionAction.fromRaw(action),
        actorUid = actorUid,
        actorName = actorName,
        actorRole = actorRole,
        aiProvisionalMarks = aiProvisionalMarks,
        finalApprovedMarks = finalApprovedMarks,
        maxMarks = maxMarks,
        isPublished = isPublished,
        reason = reason,
        overallRemarks = overallRemarks,
        questionOverrides = runCatching {
            json.decodeFromString(ListSerializer(AdminQuestionMarkOverride.serializer()), questionOverridesJson)
        }.getOrDefault(emptyList()),
        timestampEpochMs = timestampEpochMs,
        synced = synced
    )

    private fun MistakeNotebookEntryEntity.toDomain(): MistakeNotebookEntry = MistakeNotebookEntry(
        entryId = entryId,
        studentUid = studentUid,
        submissionId = submissionId,
        assessmentKind = AssessmentKind.fromRaw(assessmentKind),
        assessmentTitle = assessmentTitle,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        topicTitle = topicTitle,
        questionId = questionId,
        questionText = questionText,
        maxMarks = maxMarks,
        awardedMarks = awardedMarks,
        originalSubmittedAnswer = originalSubmittedAnswer,
        correctPoints = decodeStringList(correctPointsJson),
        missingPoints = decodeStringList(missingPointsJson),
        incorrectStatements = decodeStringList(incorrectStatementsJson),
        contradictions = decodeStringList(contradictionsJson),
        detailedExplanation = detailedExplanation,
        modelAnswer = modelAnswer,
        textbookReference = textbookReference,
        improvementSuggestions = decodeStringList(improvementSuggestionsJson),
        masteryStatus = MistakeMasteryStatus.fromRaw(masteryStatus),
        revisionCount = revisionCount,
        retryAttempts = runCatching {
            json.decodeFromString(ListSerializer(MistakeRetryAttempt.serializer()), retryAttemptsJson)
        }.getOrDefault(emptyList()),
        personalRevisionNotes = personalRevisionNotes,
        lastRevisedAtEpochMs = lastRevisedAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        synced = synced
    )

    private fun MistakeNotebookEntry.toEntity(): MistakeNotebookEntryEntity = MistakeNotebookEntryEntity(
        entryId = entryId,
        studentUid = studentUid,
        submissionId = submissionId,
        assessmentKind = assessmentKind.name,
        assessmentTitle = assessmentTitle,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        topicTitle = topicTitle,
        questionId = questionId,
        questionText = questionText,
        maxMarks = maxMarks,
        awardedMarks = awardedMarks,
        originalSubmittedAnswer = originalSubmittedAnswer,
        correctPointsJson = json.encodeToString(ListSerializer(String.serializer()), correctPoints),
        missingPointsJson = json.encodeToString(ListSerializer(String.serializer()), missingPoints),
        incorrectStatementsJson = json.encodeToString(ListSerializer(String.serializer()), incorrectStatements),
        contradictionsJson = json.encodeToString(ListSerializer(String.serializer()), contradictions),
        detailedExplanation = detailedExplanation,
        modelAnswer = modelAnswer,
        textbookReference = textbookReference,
        improvementSuggestionsJson = json.encodeToString(ListSerializer(String.serializer()), improvementSuggestions),
        masteryStatus = masteryStatus.name,
        revisionCount = revisionCount,
        retryAttemptsJson = json.encodeToString(ListSerializer(MistakeRetryAttempt.serializer()), retryAttempts),
        personalRevisionNotes = personalRevisionNotes,
        lastRevisedAtEpochMs = lastRevisedAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        synced = synced
    )

    private fun decodeStringList(raw: String): List<String> =
        runCatching { json.decodeFromString(ListSerializer(String.serializer()), raw) }.getOrDefault(emptyList())

    private companion object {
        const val TAG = "PostTestReviewRepo"
    }
}
