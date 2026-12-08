package com.example.data.academic

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.data.ai.StrictTheoryAiEvaluator
import com.example.data.local.AcademicAssessmentDao
import com.example.data.local.AcademicAuditLogEntity
import com.example.data.local.DailyScheduleTopicEntity
import com.example.data.local.DailyTheoryTestEntity
import com.example.data.local.EvaluationVersionEntity
import com.example.data.local.FormalExaminationEntity
import com.example.data.local.MistakeNotebookEntryEntity
import com.example.data.local.PostTestReviewDao
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.notifications.StudyReminderScheduler
import com.example.domain.model.AcademicAuditLogItem
import com.example.domain.model.AdminEvaluationReview
import com.example.domain.model.AdminQuestionMarkOverride
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.DailyTheoryTest
import com.example.domain.model.DayScheduleSummary
import com.example.domain.model.EvaluationVersionAction
import com.example.domain.model.EvaluationVersionRecord
import com.example.domain.model.FormalExamLifecycle
import com.example.domain.model.FormalExamination
import com.example.domain.model.MistakeMasteryStatus
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.StudentQuestionAnswer
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.domain.model.TheoryQuestionType
import com.example.domain.model.UploadedSheetPage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

object AcademicDateUtils {
    private const val DAY_MS = 86_400_000L

    fun todayEpochDay(nowMs: Long = System.currentTimeMillis()): Long {
        val offset = TimeZone.getDefault().getOffset(nowMs)
        return (nowMs + offset) / DAY_MS
    }

    fun epochDayToStartMs(epochDay: Long): Long {
        val cal = Calendar.getInstance().apply {
            val utcMidnight = epochDay * DAY_MS
            val approxOffset = TimeZone.getDefault().getOffset(utcMidnight)
            timeInMillis = utcMidnight - approxOffset
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun epochDayAndTimeToMs(epochDay: Long, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochDayToStartMs(epochDay)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun formatEpochDay(epochDay: Long, pattern: String = "EEE, dd MMM yyyy"): String {
        val sdf = SimpleDateFormat(pattern, Locale.getDefault())
        return sdf.format(Date(epochDayToStartMs(epochDay)))
    }

    fun formatDateTime(epochMs: Long, pattern: String = "dd MMM yyyy, hh:mm a"): String {
        val sdf = SimpleDateFormat(pattern, Locale.getDefault())
        return sdf.format(Date(epochMs))
    }

    fun formatTime(epochMs: Long): String {
        val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
        return sdf.format(Date(epochMs))
    }
}

class AcademicManagementRepository(
    private val context: Context?,
    private val dao: AcademicAssessmentDao,
    private val aiEvaluator: StrictTheoryAiEvaluator,
    private val enableCloudSync: Boolean = true,
    private val postTestReviewDao: PostTestReviewDao? = null
) {
    private val appContext: Context? = context?.applicationContext

    /**
     * Optional hook wired by AppContainer to notify ParentDailyReviewRepository when a student
     * completes daily topics or submits a daily theory test so linked parents on other phones
     * immediately see completion status without exposing unpublished marks/answers.
     */
    @Volatile
    var onDailyProgressUpdated: (suspend (studentUid: String, studentName: String, epochDay: Long, topicsDone: Boolean, testSubmitted: Boolean) -> Unit)? = null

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

    private val storage: FirebaseStorage? by lazy {
        if (!enableCloudSync) null else runCatching { FirebaseStorage.getInstance() }.getOrNull()
    }

    fun currentUidOrLocal(): String = auth?.currentUser?.uid ?: "local_student"

    fun currentDisplayNameOrDefault(): String =
        auth?.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth?.currentUser?.email?.substringBefore("@")
            ?: "MBBS Student"

    // =========================================================================
    // MODULE 1: DAILY ACADEMIC SCHEDULE
    // =========================================================================

    fun observeAllScheduleTopics(): Flow<List<DailyScheduleTopic>> =
        dao.observeAllScheduleTopics().map { list -> list.map { it.toDomain() } }

    fun observeScheduleTopicsForDay(epochDay: Long): Flow<List<DailyScheduleTopic>> =
        dao.observeScheduleTopicsForDay(epochDay).map { list -> list.map { it.toDomain() } }

    fun observeDaySummary(epochDay: Long, todayEpochDay: Long = AcademicDateUtils.todayEpochDay()): Flow<DayScheduleSummary> =
        observeScheduleTopicsForDay(epochDay).map { topics ->
            buildDaySummary(epochDay, topics, todayEpochDay)
        }

    fun buildDaySummary(
        epochDay: Long,
        topics: List<DailyScheduleTopic>,
        todayEpochDay: Long = AcademicDateUtils.todayEpochDay()
    ): DayScheduleSummary {
        var completed = 0
        var inProgress = 0
        var overdue = 0
        var pending = 0
        var mandatoryTotal = 0
        var mandatoryCompleted = 0

        topics.forEach { t ->
            if (t.isMandatory) {
                mandatoryTotal++
                if (t.status == ScheduleTopicStatus.COMPLETED) mandatoryCompleted++
            }
            when (t.effectiveStatus(todayEpochDay)) {
                ScheduleTopicStatus.COMPLETED -> completed++
                ScheduleTopicStatus.IN_PROGRESS -> inProgress++
                ScheduleTopicStatus.OVERDUE -> overdue++
                ScheduleTopicStatus.NOT_STARTED -> pending++
            }
        }
        val total = topics.size
        val pct = if (total == 0) 0 else ((completed * 100.0) / total).roundToInt().coerceIn(0, 100)
        // Strict requirement: Daily Theory Test unlocks ONLY when EVERY mandatory topic for that day is COMPLETED.
        val unlocked = mandatoryTotal > 0 && mandatoryCompleted == mandatoryTotal
        return DayScheduleSummary(
            epochDay = epochDay,
            topics = topics,
            totalCount = total,
            completedCount = completed,
            inProgressCount = inProgress,
            overdueCount = overdue,
            pendingCount = pending,
            mandatoryTotalCount = mandatoryTotal,
            mandatoryCompletedCount = mandatoryCompleted,
            progressPercent = pct,
            isDailyTestUnlocked = unlocked
        )
    }

    suspend fun saveScheduleTopic(
        topic: DailyScheduleTopic,
        actorUid: String,
        isAdmin: Boolean,
        reason: String
    ): Result<DailyScheduleTopic> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can create or modify assigned academic schedules."))
        }
        if (topic.topicTitle.isBlank() || topic.subjectName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Subject and topic title are required."))
        }
        val now = System.currentTimeMillis()
        val existing = dao.getScheduleTopicByIdSync(topic.id)
        val cleanId = topic.id.ifBlank { "sched_${topic.scheduledDateEpochDay}_${UUID.randomUUID().toString().take(8)}" }
        val normalized = topic.copy(
            id = cleanId,
            expectedMinutes = topic.expectedMinutes.coerceIn(5, 600),
            lastModifiedAtEpochMs = now,
            lastModifiedByUid = actorUid,
            lastModificationReason = reason.trim().ifBlank { if (existing == null) "Created by Administrator" else "Updated by Administrator" },
            createdByAdminUid = topic.createdByAdminUid.ifBlank { actorUid },
            synced = false
        )
        dao.upsertScheduleTopic(normalized.toEntity())
        applyReminderForTopic(normalized)
        recordAuditLog(
            entityType = "SCHEDULE_TOPIC",
            entityId = normalized.id,
            action = if (existing == null) "CREATED" else "UPDATED",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = existing?.let { "${it.subjectName}: ${it.topicTitle} (${it.status})" } ?: "",
            newValue = "${normalized.subjectName}: ${normalized.topicTitle} (${normalized.status.name})",
            reason = normalized.lastModificationReason
        )
        pushScheduleTopicToCloud(normalized)
        Result.success(normalized)
    }

    suspend fun deleteScheduleTopic(
        topicId: String,
        actorUid: String,
        isAdmin: Boolean,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can delete scheduled topics."))
        }
        val existing = dao.getScheduleTopicByIdSync(topicId)
            ?: return@withContext Result.failure(IllegalArgumentException("Scheduled topic not found."))
        dao.deleteScheduleTopic(topicId)
        appContext?.let { StudyReminderScheduler.cancelTaskReminder(it, "sched_$topicId") }
        recordAuditLog(
            entityType = "SCHEDULE_TOPIC",
            entityId = topicId,
            action = "DELETED",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = "${existing.subjectName} — ${existing.topicTitle}",
            newValue = "DELETED",
            reason = reason.trim().ifBlank { "Removed from schedule by Administrator" }
        )
        runCatching { db?.collection("academicSchedules")?.document(topicId)?.delete()?.await() }
        Result.success(Unit)
    }

    suspend fun rescheduleTopic(
        topicId: String,
        newEpochDay: Long,
        actorUid: String,
        isAdmin: Boolean,
        reason: String
    ): Result<DailyScheduleTopic> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can reschedule topics."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please provide a reason for rescheduling."))
        }
        val existing = dao.getScheduleTopicByIdSync(topicId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Topic not found."))
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            scheduledDateEpochDay = newEpochDay,
            lastModifiedAtEpochMs = now,
            lastModifiedByUid = actorUid,
            lastModificationReason = cleanReason,
            synced = false
        )
        dao.upsertScheduleTopic(updated.toEntity())
        recordAuditLog(
            entityType = "SCHEDULE_TOPIC",
            entityId = topicId,
            action = "RESCHEDULED",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = AcademicDateUtils.formatEpochDay(existing.scheduledDateEpochDay),
            newValue = AcademicDateUtils.formatEpochDay(newEpochDay),
            reason = cleanReason
        )
        pushScheduleTopicToCloud(updated)
        Result.success(updated)
    }

    suspend fun updateTopicStatus(
        topicId: String,
        newStatus: ScheduleTopicStatus,
        reason: String,
        actorUid: String,
        isAdmin: Boolean
    ): Result<DailyScheduleTopic> = withContext(Dispatchers.IO) {
        val existing = dao.getScheduleTopicByIdSync(topicId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Topic not found."))
        val cleanReason = reason.trim()
        // Prevent accidental silent status changes, especially unchecking/reopening a completed topic
        if (existing.status == ScheduleTopicStatus.COMPLETED && newStatus != ScheduleTopicStatus.COMPLETED && cleanReason.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("A modification reason is required to reopen or revert a completed topic.")
            )
        }
        val effectiveReason = cleanReason.ifBlank {
            when (newStatus) {
                ScheduleTopicStatus.COMPLETED -> "Marked completed after studying topic"
                ScheduleTopicStatus.IN_PROGRESS -> "Started studying topic"
                else -> "Status updated to ${newStatus.label}"
            }
        }
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            status = newStatus,
            completedAtEpochMs = if (newStatus == ScheduleTopicStatus.COMPLETED) now else null,
            completedByUid = if (newStatus == ScheduleTopicStatus.COMPLETED) actorUid else null,
            lastModifiedAtEpochMs = now,
            lastModifiedByUid = actorUid,
            lastModificationReason = effectiveReason,
            synced = false
        )
        dao.upsertScheduleTopic(updated.toEntity())
        recordAuditLog(
            entityType = "SCHEDULE_TOPIC",
            entityId = topicId,
            action = if (existing.status == ScheduleTopicStatus.COMPLETED && newStatus != ScheduleTopicStatus.COMPLETED) "REOPENED" else "STATUS_CHANGED",
            actorUid = actorUid,
            actorRole = if (isAdmin) "ADMIN" else "STUDENT",
            previousValue = existing.status.name,
            newValue = newStatus.name,
            reason = effectiveReason
        )
        pushScheduleTopicToCloud(updated)
        if (!isAdmin) {
            val dayTopics = dao.getScheduleTopicsForDaySync(updated.scheduledDateEpochDay).map { it.toDomain() }
            val mandatoryTopics = dayTopics.filter { it.isMandatory }
            val allMandatoryDone = mandatoryTopics.isNotEmpty() &&
                mandatoryTopics.all { it.status == ScheduleTopicStatus.COMPLETED }
            val testForDay = dao.getDailyTestForDaySync(updated.scheduledDateEpochDay)?.toDomain()
            val dailyTestSubmitted = if (testForDay != null) {
                dao.getSubmissionsForAssessmentAndStudentSync(testForDay.id, actorUid).any {
                    it.status != SubmissionWorkflowStatus.IN_PROGRESS.name
                }
            } else {
                false
            }
            val resolvedStudentName = runCatching {
                Firebase.auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            }.getOrNull().orEmpty()
            runCatching {
                onDailyProgressUpdated?.invoke(
                    actorUid,
                    resolvedStudentName,
                    updated.scheduledDateEpochDay,
                    allMandatoryDone,
                    dailyTestSubmitted
                )
            }
        }
        Result.success(updated)
    }

    suspend fun toggleTopicReminder(
        topicId: String,
        enabled: Boolean,
        hour: Int,
        minute: Int,
        actorUid: String
    ): Result<DailyScheduleTopic> = withContext(Dispatchers.IO) {
        val existing = dao.getScheduleTopicByIdSync(topicId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Topic not found."))
        val updated = existing.copy(
            reminderEnabled = enabled,
            reminderHour = hour.coerceIn(0, 23),
            reminderMinute = minute.coerceIn(0, 59),
            lastModifiedAtEpochMs = System.currentTimeMillis(),
            lastModifiedByUid = actorUid,
            lastModificationReason = if (enabled) "Schedule reminder enabled" else "Schedule reminder disabled",
            synced = false
        )
        dao.upsertScheduleTopic(updated.toEntity())
        applyReminderForTopic(updated)
        pushScheduleTopicToCloud(updated)
        Result.success(updated)
    }

    private fun applyReminderForTopic(topic: DailyScheduleTopic) {
        val ctx = appContext ?: return
        val reminderKey = "sched_${topic.id}"
        if (topic.reminderEnabled && topic.status != ScheduleTopicStatus.COMPLETED) {
            StudyReminderScheduler.scheduleTaskReminder(
                context = ctx,
                taskId = reminderKey,
                title = "${topic.topicTitle} (${topic.chapterTitle})",
                subjectName = topic.subjectName,
                hour = topic.reminderHour,
                minute = topic.reminderMinute
            )
        } else {
            StudyReminderScheduler.cancelTaskReminder(ctx, reminderKey)
        }
    }

    // =========================================================================
    // MODULE 2: DAILY THEORY ASSESSMENT
    // =========================================================================

    fun observeAllDailyTests(): Flow<List<DailyTheoryTest>> =
        dao.observeAllDailyTests().map { list -> list.map { it.toDomain() } }

    fun observeDailyTestForDay(epochDay: Long): Flow<DailyTheoryTest?> =
        dao.observeDailyTestForDay(epochDay).map { it?.toDomain() }

    suspend fun generateAndSaveDailyTest(
        epochDay: Long,
        totalMarks: Int,
        passingMarks: Int,
        durationMinutes: Int,
        questionCount: Int,
        allowedTypes: List<TheoryQuestionType>,
        instructions: String,
        adminUid: String,
        isAdmin: Boolean
    ): Result<DailyTheoryTest> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can configure or regenerate Daily Theory Tests."))
        }
        val topics = dao.getScheduleTopicsForDaySync(epochDay).map { it.toDomain() }
        if (topics.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("No topics are scheduled for ${AcademicDateUtils.formatEpochDay(epochDay)}. Add Daily Schedule topics first.")
            )
        }

        val previousStems = dao.getAllDailyTestsSync().flatMap { entity ->
            entity.toDomain().questions.map { it.questionText }
        }
        val safeTotal = totalMarks.coerceIn(5, 200)
        val safePassing = passingMarks.coerceIn(0, safeTotal)
        val safeDuration = durationMinutes.coerceIn(10, 240)
        val safeCount = questionCount.coerceIn(1, 20)

        val generatedQuestions = aiEvaluator.generateDailyTheoryQuestions(
            topics = topics,
            questionCount = safeCount,
            totalMarks = safeTotal,
            allowedTypes = allowedTypes,
            previouslyAskedStems = previousStems
        )
        if (generatedQuestions.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Unable to generate daily test questions."))
        }

        val testId = "dtt_$epochDay"
        val subjects = topics.map { it.subjectName }.distinct()
        val test = DailyTheoryTest(
            id = testId,
            scheduledDateEpochDay = epochDay,
            title = "Daily Theory Assessment — ${AcademicDateUtils.formatEpochDay(epochDay, "dd MMM yyyy")}",
            subjectNames = subjects,
            topicIds = topics.map { it.id },
            topicTitles = topics.map { "${it.subjectName}: ${it.topicTitle}" },
            totalMarks = generatedQuestions.sumOf { it.maxMarks },
            passingMarks = safePassing.coerceAtMost(generatedQuestions.sumOf { it.maxMarks }),
            durationMinutes = safeDuration,
            questionCount = generatedQuestions.size,
            instructions = instructions.trim().ifBlank { defaultDailyTestInstructions(safeDuration, generatedQuestions.sumOf { it.maxMarks }) },
            questions = generatedQuestions,
            configuredByAdminUid = adminUid,
            createdAtEpochMs = System.currentTimeMillis(),
            synced = false
        )
        dao.upsertDailyTest(test.toEntity())
        recordAuditLog(
            entityType = "DAILY_THEORY_TEST",
            entityId = test.id,
            action = "CONFIGURED",
            actorUid = adminUid,
            actorRole = "ADMIN",
            previousValue = "",
            newValue = "${test.questionCount} Qs / ${test.totalMarks} Marks / ${test.durationMinutes} min",
            reason = "Configured from ${topics.size} scheduled topic(s) for ${AcademicDateUtils.formatEpochDay(epochDay)}"
        )
        pushDailyTestToCloud(test)
        Result.success(test)
    }

    suspend fun saveCustomDailyTest(
        test: DailyTheoryTest,
        adminUid: String,
        isAdmin: Boolean
    ): Result<DailyTheoryTest> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can modify Daily Theory Tests."))
        }
        if (test.questions.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("At least one theory question is required."))
        }
        val recalculatedTotal = test.questions.sumOf { it.maxMarks }
        val normalized = test.copy(
            id = test.id.ifBlank { "dtt_${test.scheduledDateEpochDay}" },
            totalMarks = recalculatedTotal,
            passingMarks = test.passingMarks.coerceIn(0, recalculatedTotal),
            questionCount = test.questions.size,
            configuredByAdminUid = adminUid,
            createdAtEpochMs = if (test.createdAtEpochMs > 0) test.createdAtEpochMs else System.currentTimeMillis(),
            synced = false
        )
        dao.upsertDailyTest(normalized.toEntity())
        recordAuditLog(
            entityType = "DAILY_THEORY_TEST",
            entityId = normalized.id,
            action = "UPDATED",
            actorUid = adminUid,
            actorRole = "ADMIN",
            previousValue = "",
            newValue = "${normalized.questionCount} Qs / ${normalized.totalMarks} Marks",
            reason = "Administrator updated daily theory test questions & rubric"
        )
        pushDailyTestToCloud(normalized)
        Result.success(normalized)
    }

    suspend fun startOrResumeDailyTest(
        epochDay: Long,
        studentUid: String,
        studentName: String,
        isAdmin: Boolean = false
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        val topics = dao.getScheduleTopicsForDaySync(epochDay).map { it.toDomain() }
        val summary = buildDaySummary(epochDay, topics)
        if (!summary.isDailyTestUnlocked) {
            val remaining = (summary.mandatoryTotalCount - summary.mandatoryCompletedCount).coerceAtLeast(0)
            return@withContext Result.failure(
                IllegalStateException(
                    if (summary.mandatoryTotalCount == 0) {
                        "No mandatory topics are scheduled for this day yet."
                    } else {
                        "Daily Theory Test is locked. Complete all $remaining remaining mandatory topic(s) in Daily Schedule first."
                    }
                )
            )
        }

        // Load configured test or auto-generate strictly from today's completed topics if none configured yet
        var test = dao.getDailyTestForDaySync(epochDay)?.toDomain()
        if (test == null) {
            val prevStems = dao.getAllDailyTestsSync().flatMap { it.toDomain().questions.map { q -> q.questionText } }
            val defaultCount = topics.size.coerceIn(2, 5)
            val defaultTotal = defaultCount * 5
            val generated = aiEvaluator.generateDailyTheoryQuestions(
                topics = topics,
                questionCount = defaultCount,
                totalMarks = defaultTotal,
                allowedTypes = listOf(
                    TheoryQuestionType.SHORT_ANSWER,
                    TheoryQuestionType.STRUCTURED,
                    TheoryQuestionType.CLINICAL_CASE
                ),
                previouslyAskedStems = prevStems
            )
            test = DailyTheoryTest(
                id = "dtt_$epochDay",
                scheduledDateEpochDay = epochDay,
                title = "Daily Theory Assessment — ${AcademicDateUtils.formatEpochDay(epochDay, "dd MMM yyyy")}",
                subjectNames = topics.map { it.subjectName }.distinct(),
                topicIds = topics.map { it.id },
                topicTitles = topics.map { "${it.subjectName}: ${it.topicTitle}" },
                totalMarks = generated.sumOf { it.maxMarks },
                passingMarks = (generated.sumOf { it.maxMarks } / 2).coerceAtLeast(1),
                durationMinutes = (defaultCount * 10).coerceIn(25, 90),
                questionCount = generated.size,
                instructions = defaultDailyTestInstructions((defaultCount * 10).coerceIn(25, 90), generated.sumOf { it.maxMarks }),
                questions = generated,
                configuredByAdminUid = if (isAdmin) studentUid else "auto_schedule_engine",
                createdAtEpochMs = System.currentTimeMillis(),
                synced = false
            )
            dao.upsertDailyTest(test.toEntity())
            pushDailyTestToCloud(test)
        }

        val existingAttempts = dao.getSubmissionsForAssessmentAndStudentSync(test.id, studentUid).map { it.toDomain() }
        val active = existingAttempts.firstOrNull { it.status == SubmissionWorkflowStatus.IN_PROGRESS }
        if (active != null) return@withContext Result.success(active)

        val submitted = existingAttempts.firstOrNull()
        if (submitted != null) {
            // Prevent unauthorized editing after final submission
            return@withContext Result.success(submitted)
        }

        val now = System.currentTimeMillis()
        val submission = AssessmentSubmission(
            id = "sub_dtt_${epochDay}_${UUID.randomUUID().toString().take(8)}",
            assessmentKind = AssessmentKind.DAILY_THEORY_TEST,
            assessmentId = test.id,
            assessmentTitle = test.title,
            subjectName = test.subjectNames.joinToString(", ").ifBlank { "MBBS Theory" },
            scheduledDateEpochDay = epochDay,
            studentUid = studentUid,
            studentName = studentName,
            attemptNumber = 1,
            status = SubmissionWorkflowStatus.IN_PROGRESS,
            startedAtEpochMs = now,
            answers = test.questions.map { q -> StudentQuestionAnswer(questionId = q.id) },
            maxMarks = test.totalMarks,
            isPublishedToStudent = false,
            synced = false
        )
        dao.upsertSubmission(submission.toEntity())
        pushSubmissionToCloud(submission)
        Result.success(submission)
    }

    // =========================================================================
    // MODULE 3: SEPARATE FORMAL EXAMINATION CENTRE
    // =========================================================================

    fun observeAllFormalExams(): Flow<List<FormalExamination>> =
        dao.observeAllFormalExams().map { list -> list.map { it.toDomain() } }

    fun observeFormalExamById(examId: String): Flow<FormalExamination?> =
        dao.observeFormalExamById(examId).map { it?.toDomain() }

    suspend fun saveFormalExam(
        exam: FormalExamination,
        actorUid: String,
        isAdmin: Boolean,
        reason: String
    ): Result<FormalExamination> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can create or manage Formal Examinations."))
        }
        if (exam.title.isBlank() || exam.subjectName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Examination title and subject are required."))
        }
        if (exam.windowEndEpochMs < exam.windowStartEpochMs) {
            return@withContext Result.failure(IllegalArgumentException("Examination end time must be after start time."))
        }
        if (exam.lifecycle != FormalExamLifecycle.DRAFT && exam.questions.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Add at least one question before scheduling or publishing a Formal Examination."))
        }
        val now = System.currentTimeMillis()
        val existing = dao.getFormalExamByIdSync(exam.id)
        val cleanId = exam.id.ifBlank { "fexam_${UUID.randomUUID().toString().take(10)}" }
        val totalQMarks = exam.questions.sumOf { it.maxMarks }.takeIf { it > 0 } ?: exam.maxMarks
        val normalized = exam.copy(
            id = cleanId,
            maxMarks = totalQMarks,
            passingMarks = exam.passingMarks.coerceIn(0, totalQMarks),
            durationMinutes = exam.durationMinutes.coerceIn(10, 360),
            instructions = exam.instructions.trim().ifBlank {
                defaultFormalExamInstructions(exam.subjectName, exam.durationMinutes, totalQMarks, exam.passingMarks)
            },
            createdByAdminUid = exam.createdByAdminUid.ifBlank { actorUid },
            createdAtEpochMs = if (exam.createdAtEpochMs > 0) exam.createdAtEpochMs else now,
            updatedAtEpochMs = now,
            synced = false
        )
        dao.upsertFormalExam(normalized.toEntity())
        recordAuditLog(
            entityType = "FORMAL_EXAM",
            entityId = normalized.id,
            action = if (existing == null) "CREATED" else "UPDATED",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = existing?.lifecycleState ?: "",
            newValue = "${normalized.lifecycle.name} (${normalized.questions.size} Qs, ${normalized.maxMarks} Marks)",
            reason = reason.trim().ifBlank { "Formal examination saved by Administrator" }
        )
        pushFormalExamToCloud(normalized)
        Result.success(normalized)
    }

    suspend fun updateFormalExamLifecycle(
        examId: String,
        newLifecycle: FormalExamLifecycle,
        reason: String,
        actorUid: String,
        isAdmin: Boolean
    ): Result<FormalExamination> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can update Formal Examination status."))
        }
        val cleanReason = reason.trim()
        if ((newLifecycle == FormalExamLifecycle.CANCELLED || newLifecycle == FormalExamLifecycle.REOPENED) && cleanReason.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("A recorded reason is required to cancel or reopen an examination."))
        }
        val existing = dao.getFormalExamByIdSync(examId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Formal Examination not found."))
        if (newLifecycle in listOf(FormalExamLifecycle.SCHEDULED, FormalExamLifecycle.PUBLISHED) && existing.questions.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Cannot publish an examination with zero questions."))
        }
        val updated = existing.copy(
            lifecycle = newLifecycle,
            statusReason = cleanReason.ifBlank { "Status updated to ${newLifecycle.label}" },
            updatedAtEpochMs = System.currentTimeMillis(),
            synced = false
        )
        dao.upsertFormalExam(updated.toEntity())
        recordAuditLog(
            entityType = "FORMAL_EXAM",
            entityId = examId,
            action = "LIFECYCLE_${newLifecycle.name}",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = existing.lifecycle.name,
            newValue = newLifecycle.name,
            reason = updated.statusReason
        )
        pushFormalExamToCloud(updated)
        Result.success(updated)
    }

    suspend fun authorizeFormalExamRetake(
        examId: String,
        studentUid: String,
        reason: String,
        actorUid: String,
        isAdmin: Boolean
    ): Result<FormalExamination> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can authorize retakes."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter an official reason for authorizing a retake."))
        }
        val existing = dao.getFormalExamByIdSync(examId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Formal Examination not found."))
        val updatedUids = (existing.allowRetakeForUids + studentUid).distinct()
        val updated = existing.copy(
            allowRetakeForUids = updatedUids,
            statusReason = cleanReason,
            updatedAtEpochMs = System.currentTimeMillis(),
            synced = false
        )
        dao.upsertFormalExam(updated.toEntity())
        recordAuditLog(
            entityType = "FORMAL_EXAM",
            entityId = examId,
            action = "RETAKE_AUTHORIZED",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = existing.allowRetakeForUids.joinToString(","),
            newValue = updatedUids.joinToString(","),
            reason = "Authorized retake for $studentUid: $cleanReason"
        )
        pushFormalExamToCloud(updated)
        Result.success(updated)
    }

    suspend fun deleteFormalExam(
        examId: String,
        actorUid: String,
        isAdmin: Boolean,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can delete Formal Examinations."))
        }
        val existing = dao.getFormalExamByIdSync(examId)
            ?: return@withContext Result.failure(IllegalArgumentException("Formal Examination not found."))
        dao.deleteFormalExam(examId)
        recordAuditLog(
            entityType = "FORMAL_EXAM",
            entityId = examId,
            action = "DELETED",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = existing.title,
            newValue = "DELETED",
            reason = reason.trim().ifBlank { "Deleted by Administrator" }
        )
        runCatching { db?.collection("formalExaminations")?.document(examId)?.delete()?.await() }
        Result.success(Unit)
    }

    suspend fun startOrResumeFormalExam(
        examId: String,
        studentUid: String,
        studentName: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        val exam = dao.getFormalExamByIdSync(examId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Formal Examination not found."))

        if (exam.lifecycle == FormalExamLifecycle.DRAFT) {
            return@withContext Result.failure(IllegalStateException("This examination has not been published yet."))
        }
        if (exam.lifecycle == FormalExamLifecycle.CANCELLED) {
            return@withContext Result.failure(IllegalStateException("This examination was cancelled: ${exam.statusReason.ifBlank { "See administrator notice" }}"))
        }

        val existingAttempts = dao.getSubmissionsForAssessmentAndStudentSync(exam.id, studentUid).map { it.toDomain() }
        val active = existingAttempts.firstOrNull { it.status == SubmissionWorkflowStatus.IN_PROGRESS }
        if (active != null) return@withContext Result.success(active)

        val retakeAuthorized = studentUid in exam.allowRetakeForUids
        if (existingAttempts.isNotEmpty() && !retakeAuthorized) {
            return@withContext Result.failure(
                IllegalStateException("You have already submitted this examination. Multiple submissions are locked unless a retake is authorized by the Administrator.")
            )
        }

        val withinWindow = nowMs in exam.windowStartEpochMs..exam.windowEndEpochMs
        if (!withinWindow && exam.lifecycle != FormalExamLifecycle.REOPENED && !retakeAuthorized) {
            return@withContext if (nowMs < exam.windowStartEpochMs) {
                Result.failure(
                    IllegalStateException("Examination opens on ${AcademicDateUtils.formatDateTime(exam.windowStartEpochMs)}.")
                )
            } else {
                Result.failure(
                    IllegalStateException("The authorized examination window closed on ${AcademicDateUtils.formatDateTime(exam.windowEndEpochMs)}. Contact Administrator if reopening is required.")
                )
            }
        }

        val attemptNo = (existingAttempts.maxOfOrNull { it.attemptNumber } ?: 0) + 1
        val submission = AssessmentSubmission(
            id = "sub_fexam_${exam.id.take(16)}_${attemptNo}_${UUID.randomUUID().toString().take(6)}",
            assessmentKind = AssessmentKind.FORMAL_EXAM,
            assessmentId = exam.id,
            assessmentTitle = exam.title,
            subjectName = exam.subjectName,
            scheduledDateEpochDay = exam.examDateEpochDay,
            studentUid = studentUid,
            studentName = studentName,
            attemptNumber = attemptNo,
            status = SubmissionWorkflowStatus.IN_PROGRESS,
            startedAtEpochMs = nowMs,
            answers = exam.questions.map { q -> StudentQuestionAnswer(questionId = q.id) },
            maxMarks = exam.maxMarks,
            isPublishedToStudent = false,
            synced = false
        )
        dao.upsertSubmission(submission.toEntity())
        pushSubmissionToCloud(submission)
        Result.success(submission)
    }

    // =========================================================================
    // SUBMISSIONS, AUTO-SAVE, HANDWRITTEN SHEET UPLOADS & AI EVALUATION
    // =========================================================================

    fun observeAllSubmissions(): Flow<List<AssessmentSubmission>> =
        dao.observeAllSubmissions().map { list -> list.map { it.toDomain() } }

    fun observeSubmissionsForStudent(studentUid: String): Flow<List<AssessmentSubmission>> =
        dao.observeSubmissionsForStudent(studentUid).map { list -> list.map { it.toDomain() } }

    fun observeSubmissionById(submissionId: String): Flow<AssessmentSubmission?> =
        dao.observeSubmissionById(submissionId).map { it?.toDomain() }

    suspend fun getQuestionsForSubmission(submission: AssessmentSubmission): List<AssessmentQuestion> =
        withContext(Dispatchers.IO) {
            val localQuestions = when (submission.assessmentKind) {
                AssessmentKind.DAILY_THEORY_TEST ->
                    dao.getDailyTestByIdSync(submission.assessmentId)?.toDomain()?.questions.orEmpty()
                AssessmentKind.FORMAL_EXAM ->
                    dao.getFormalExamByIdSync(submission.assessmentId)?.toDomain()?.questions.orEmpty()
            }
            if (localQuestions.isNotEmpty()) return@withContext localQuestions

            // Pull assessment paper on demand from Firestore if Admin phone hasn't cached it yet
            val firestore = db
            if (firestore != null && auth?.currentUser != null) {
                val remoteQuestions = runCatching {
                    when (submission.assessmentKind) {
                        AssessmentKind.DAILY_THEORY_TEST -> {
                            val doc = firestore.collection("dailyTheoryTests")
                                .document(submission.assessmentId)
                                .get()
                                .await()
                            parseDailyTestFromDoc(doc.id, doc.data)?.also { remote ->
                                dao.upsertDailyTest(remote.copy(synced = true).toEntity())
                            }?.questions.orEmpty()
                        }
                        AssessmentKind.FORMAL_EXAM -> {
                            val doc = firestore.collection("formalExaminations")
                                .document(submission.assessmentId)
                                .get()
                                .await()
                            parseFormalExamFromDoc(doc.id, doc.data)?.also { remote ->
                                dao.upsertFormalExam(remote.copy(synced = true).toEntity())
                            }?.questions.orEmpty()
                        }
                    }
                }.getOrDefault(emptyList())
                if (remoteQuestions.isNotEmpty()) return@withContext remoteQuestions
            }

            // Final fallback: reconstruct question list from AI evaluation or recorded student answer IDs
            val aiEvalQs = submission.aiEvaluation?.questionEvaluations.orEmpty()
            if (aiEvalQs.isNotEmpty()) {
                return@withContext aiEvalQs.mapIndexed { idx, qe ->
                    AssessmentQuestion(
                        id = qe.questionId,
                        orderIndex = idx,
                        questionText = qe.questionText.ifBlank { "Question ${idx + 1} (${submission.subjectName})" },
                        questionType = TheoryQuestionType.SHORT_ANSWER.name,
                        subjectName = submission.subjectName,
                        maxMarks = qe.maxMarks.toInt().coerceAtLeast(1),
                        modelAnswer = qe.modelAnswer,
                        textbookReference = qe.textbookReference
                    )
                }
            }

            if (submission.answers.isNotEmpty()) {
                val perMarks = (submission.maxMarks / submission.answers.size.coerceAtLeast(1)).coerceAtLeast(1)
                return@withContext submission.answers.mapIndexed { idx, ans ->
                    AssessmentQuestion(
                        id = ans.questionId,
                        orderIndex = idx,
                        questionText = "${submission.subjectName} — Question ${idx + 1} (${submission.assessmentTitle})",
                        questionType = TheoryQuestionType.SHORT_ANSWER.name,
                        subjectName = submission.subjectName,
                        maxMarks = perMarks
                    )
                }
            }

            emptyList()
        }

    suspend fun saveDraftAnswer(
        submissionId: String,
        questionId: String,
        typedAnswer: String
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))
        if (current.status != SubmissionWorkflowStatus.IN_PROGRESS) {
            return@withContext Result.failure(SecurityException("This assessment is already submitted and locked against editing."))
        }
        val now = System.currentTimeMillis()
        val existingList = current.answers.toMutableList()
        val idx = existingList.indexOfFirst { it.questionId == questionId }
        if (idx >= 0) {
            existingList[idx] = existingList[idx].copy(typedAnswer = typedAnswer, lastSavedAtEpochMs = now)
        } else {
            existingList.add(StudentQuestionAnswer(questionId = questionId, typedAnswer = typedAnswer, lastSavedAtEpochMs = now))
        }
        val updated = current.copy(answers = existingList, synced = false)
        dao.upsertSubmission(updated.toEntity())
        Result.success(updated)
    }

    suspend fun attachAnswerSheetPage(
        submissionId: String,
        questionId: String?,
        sourceUri: Uri,
        displayName: String,
        mimeType: String
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))
        if (current.status != SubmissionWorkflowStatus.IN_PROGRESS) {
            return@withContext Result.failure(SecurityException("Cannot attach sheets after final submission."))
        }
        val ctx = appContext
            ?: return@withContext Result.failure(IllegalStateException("Context unavailable to copy answer sheet."))

        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank {
            if (mimeType == "application/pdf") "answer_sheet.pdf" else "answer_page.jpg"
        }
        val dir = File(ctx.filesDir, "assessment_sheets/$submissionId").apply { mkdirs() }
        val localFile = File(dir, "${System.currentTimeMillis()}_$safeName")

        runCatching {
            ctx.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(localFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to read selected file.")
        }.onFailure { err ->
            return@withContext Result.failure(err)
        }

        if (localFile.length() > 15L * 1024L * 1024L) {
            localFile.delete()
            return@withContext Result.failure(IllegalArgumentException("File exceeds 15 MB limit. Please upload a smaller image or PDF."))
        }

        val localUriStr = Uri.fromFile(localFile).toString()
        var storagePath = ""
        var downloadUrl = ""

        // Best-effort Firebase Storage upload when online & signed in
        val signedUid = auth?.currentUser?.uid
        if (signedUid != null && storage != null) {
            runCatching {
                val path = "assessmentSheets/$signedUid/$submissionId/${localFile.name}"
                val ref = storage!!.reference.child(path)
                ref.putFile(Uri.fromFile(localFile)).await()
                storagePath = path
                downloadUrl = ref.downloadUrl.await().toString()
            }.onFailure {
                Log.w(TAG, "Offline or storage upload deferred; local sheet copy preserved safely", it)
            }
        }

        val nextOrder = if (questionId == null) {
            (current.uploadedSheets.maxOfOrNull { it.pageOrder } ?: 0) + 1
        } else {
            val qAns = current.answers.firstOrNull { it.questionId == questionId }
            (qAns?.attachedPages?.maxOfOrNull { it.pageOrder } ?: 0) + 1
        }

        val sheetHash = sha256Hex(localFile.readBytes())
        val newPage = UploadedSheetPage(
            pageOrder = nextOrder,
            fileName = safeName,
            mimeType = mimeType,
            localUri = localUriStr,
            storagePath = storagePath,
            downloadUrl = downloadUrl,
            sha256Checksum = sheetHash,
            uploadedAtEpochMs = System.currentTimeMillis()
        )

        val updated = if (questionId == null) {
            current.copy(uploadedSheets = current.uploadedSheets + newPage, synced = false)
        } else {
            val list = current.answers.toMutableList()
            val idx = list.indexOfFirst { it.questionId == questionId }
            if (idx >= 0) {
                list[idx] = list[idx].copy(
                    attachedPages = list[idx].attachedPages + newPage,
                    lastSavedAtEpochMs = System.currentTimeMillis()
                )
            } else {
                list.add(
                    StudentQuestionAnswer(
                        questionId = questionId,
                        attachedPages = listOf(newPage),
                        lastSavedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
            current.copy(answers = list, synced = false)
        }

        dao.upsertSubmission(updated.toEntity())
        Result.success(updated)
    }

    suspend fun removeAnswerSheetPage(
        submissionId: String,
        questionId: String?,
        pageOrder: Int
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))
        if (current.status != SubmissionWorkflowStatus.IN_PROGRESS) {
            return@withContext Result.failure(SecurityException("Cannot modify sheets after final submission."))
        }
        val updated = if (questionId == null) {
            val remaining = current.uploadedSheets.filterNot { it.pageOrder == pageOrder }
                .mapIndexed { idx, p -> p.copy(pageOrder = idx + 1) }
            current.copy(uploadedSheets = remaining, synced = false)
        } else {
            val list = current.answers.map { ans ->
                if (ans.questionId != questionId) ans
                else ans.copy(
                    attachedPages = ans.attachedPages.filterNot { it.pageOrder == pageOrder }
                        .mapIndexed { idx, p -> p.copy(pageOrder = idx + 1) }
                )
            }
            current.copy(answers = list, synced = false)
        }
        dao.upsertSubmission(updated.toEntity())
        Result.success(updated)
    }

    suspend fun submitAssessmentAndEvaluate(
        submissionId: String
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))
        if (current.status != SubmissionWorkflowStatus.IN_PROGRESS) {
            return@withContext Result.failure(IllegalStateException("This submission has already been finalized."))
        }
        val now = System.currentTimeMillis()
        val prefix = if (current.assessmentKind == AssessmentKind.DAILY_THEORY_TEST) "DTT" else "FEX"
        val receipt = "MEDAS-$prefix-${abs(submissionId.hashCode() % 900000 + 100000)}"

        // Ensure any locally attached handwritten sheets are uploaded to Firebase Storage BEFORE locking checksum
        val prepared = ensureSubmissionSheetsUploaded(current)

        // Step 1: Lock submission immediately in Room with SHA-256 integrity digest so original answers/sheets are permanently preserved
        val submissionChecksum = computeOriginalSubmissionChecksum(prepared.answers, prepared.uploadedSheets)
        val locked = prepared.copy(
            status = SubmissionWorkflowStatus.SUBMITTED,
            submittedAtEpochMs = now,
            receiptCode = receipt,
            isPublishedToStudent = false,
            originalSubmissionChecksum = submissionChecksum,
            synced = false
        )
        dao.upsertSubmission(locked.toEntity())

        // If Formal Exam retake was used, consume retake authorization so retake is single-use
        if (locked.assessmentKind == AssessmentKind.FORMAL_EXAM) {
            dao.getFormalExamByIdSync(locked.assessmentId)?.toDomain()?.let { exam ->
                if (locked.studentUid in exam.allowRetakeForUids) {
                    val consumed = exam.copy(
                        allowRetakeForUids = exam.allowRetakeForUids.filterNot { it == locked.studentUid },
                        updatedAtEpochMs = now,
                        synced = false
                    )
                    dao.upsertFormalExam(consumed.toEntity())
                    pushFormalExamToCloud(consumed)
                }
            }
        }

        recordAuditLog(
            entityType = "ASSESSMENT_SUBMISSION",
            entityId = locked.id,
            action = "SUBMITTED",
            actorUid = locked.studentUid,
            actorRole = "STUDENT",
            previousValue = SubmissionWorkflowStatus.IN_PROGRESS.name,
            newValue = "SUBMITTED (Receipt: $receipt, SHA-256: ${submissionChecksum.take(12)})",
            reason = "Final student submission permanently locked"
        )
        pushSubmissionToCloud(locked)

        if (locked.assessmentKind == AssessmentKind.DAILY_THEORY_TEST) {
            val dayTopics = dao.getScheduleTopicsForDaySync(locked.scheduledDateEpochDay)
                .filter { it.assignedStudentUid == "ALL" || it.assignedStudentUid == locked.studentUid }
            val mandatory = dayTopics.filter { it.isMandatory }
            val allMandatoryDone = mandatory.isNotEmpty() && mandatory.all { it.status == ScheduleTopicStatus.COMPLETED.name }
            runCatching {
                onDailyProgressUpdated?.invoke(
                    locked.studentUid,
                    locked.studentName,
                    locked.scheduledDateEpochDay,
                    allMandatoryDone,
                    true
                )
            }
        }

        // Step 2: Run Strict AI Theory Evaluation Engine (Provisional only — requires Admin review!)
        val questions = getQuestionsForSubmission(locked)
        val underEval = locked.copy(status = SubmissionWorkflowStatus.UNDER_EVALUATION)
        dao.upsertSubmission(underEval.toEntity())

        val aiReport = aiEvaluator.evaluateSubmission(
            questions = questions,
            answers = locked.answers,
            generalUploadedSheets = locked.uploadedSheets,
            subjectName = locked.subjectName,
            submissionId = locked.id
        )

        val nextVersion = if (!aiReport.pendingOnlineAi) {
            recordEvaluationVersion(
                submissionId = locked.id,
                action = EvaluationVersionAction.AI_PROVISIONAL_GENERATED,
                actorUid = "system_ai",
                actorName = "MED SIGN Strict AI Evaluator",
                actorRole = "SYSTEM_AI",
                aiProvisionalMarks = aiReport.totalAiMarks,
                finalApprovedMarks = null,
                maxMarks = aiReport.totalMaxMarks,
                isPublished = false,
                reason = "Initial provisional AI evaluation generated (awaiting Administrator verification)",
                overallRemarks = aiReport.overallSummary,
                questionOverrides = emptyList()
            )
        } else locked.evaluationVersion

        val evaluated = underEval.copy(
            status = if (aiReport.pendingOnlineAi) SubmissionWorkflowStatus.UNDER_EVALUATION else SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL,
            aiEvaluation = aiReport,
            aiProvisionalMarks = if (aiReport.pendingOnlineAi) null else aiReport.totalAiMarks,
            isPublishedToStudent = false, // Strictly awaits Administrator review & publication!
            evaluationVersion = nextVersion,
            synced = false
        )
        dao.upsertSubmission(evaluated.toEntity())
        pushSubmissionToCloud(evaluated)
        Result.success(evaluated)
    }

    // =========================================================================
    // MODULE 5: ADMINISTRATOR EVALUATION REVIEW & PUBLICATION
    // =========================================================================

    suspend fun rerunAiEvaluation(
        submissionId: String,
        actorUid: String,
        isAdmin: Boolean
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can re-run AI evaluation."))
        }
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))
        val questions = getQuestionsForSubmission(current)
        val aiReport = aiEvaluator.evaluateSubmission(
            questions = questions,
            answers = current.answers,
            generalUploadedSheets = current.uploadedSheets,
            subjectName = current.subjectName,
            submissionId = current.id
        )
        val nextVersion = if (!aiReport.pendingOnlineAi) {
            recordEvaluationVersion(
                submissionId = submissionId,
                action = EvaluationVersionAction.AI_PROVISIONAL_GENERATED,
                actorUid = actorUid,
                actorName = "Administrator (AI Re-run)",
                actorRole = "ADMIN",
                aiProvisionalMarks = aiReport.totalAiMarks,
                finalApprovedMarks = current.finalApprovedMarks,
                maxMarks = aiReport.totalMaxMarks,
                isPublished = current.isPublishedToStudent,
                reason = "Administrator re-ran provisional AI rubric evaluation",
                overallRemarks = aiReport.overallSummary,
                questionOverrides = current.adminReview?.questionOverrides.orEmpty()
            )
        } else current.evaluationVersion

        val updated = current.copy(
            status = if (current.isPublishedToStudent) {
                current.status
            } else if (aiReport.pendingOnlineAi) {
                SubmissionWorkflowStatus.UNDER_EVALUATION
            } else {
                SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL
            },
            aiEvaluation = aiReport,
            aiProvisionalMarks = if (aiReport.pendingOnlineAi) current.aiProvisionalMarks else aiReport.totalAiMarks,
            evaluationVersion = nextVersion,
            synced = false
        )
        dao.upsertSubmission(updated.toEntity())
        recordAuditLog(
            entityType = "ASSESSMENT_SUBMISSION",
            entityId = submissionId,
            action = "AI_EVALUATION_RERUN",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = current.aiProvisionalMarks?.toString() ?: "None",
            newValue = if (aiReport.pendingOnlineAi) "Pending Online AI" else "${aiReport.totalAiMarks} / ${aiReport.totalMaxMarks} (Provisional)",
            reason = "Administrator triggered AI theory evaluation"
        )
        pushSubmissionToCloud(updated)
        Result.success(updated)
    }

    suspend fun rejectAiEvaluation(
        submissionId: String,
        rejectionReason: String,
        actorUid: String,
        actorName: String,
        isAdmin: Boolean
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can reject AI evaluations."))
        }
        val cleanReason = rejectionReason.trim()
        if (cleanReason.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("A mandatory reason is required to reject an AI evaluation."))
        }
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))

        val nextVersion = recordEvaluationVersion(
            submissionId = submissionId,
            action = EvaluationVersionAction.ADMIN_REJECTED_AI,
            actorUid = actorUid,
            actorName = actorName.ifBlank { "Administrator" },
            actorRole = "ADMIN",
            aiProvisionalMarks = current.aiProvisionalMarks,
            finalApprovedMarks = null,
            maxMarks = current.maxMarks.toDouble(),
            isPublished = false,
            reason = cleanReason,
            overallRemarks = "AI evaluation rejected — held for manual faculty grading or re-evaluation.",
            questionOverrides = emptyList()
        )

        // Original student answers & uploaded sheets remain untouched!
        val updated = current.copy(
            status = SubmissionWorkflowStatus.REJECTED_FOR_REVALUATION,
            isPublishedToStudent = false,
            publishedAtEpochMs = null,
            evaluationVersion = nextVersion,
            synced = false
        )
        dao.upsertSubmission(updated.toEntity())
        postTestReviewDao?.deleteMistakesForSubmission(submissionId)

        recordAuditLog(
            entityType = "ASSESSMENT_SUBMISSION",
            entityId = submissionId,
            action = "AI_EVALUATION_REJECTED",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = "Status: ${current.status.name}, AI Provisional: ${current.aiProvisionalMarks ?: "N/A"}",
            newValue = "REJECTED_FOR_REVALUATION (Unpublished)",
            reason = cleanReason
        )
        pushSubmissionToCloud(updated)
        Result.success(updated)
    }

    suspend fun withdrawPublishedResult(
        submissionId: String,
        withdrawReason: String,
        actorUid: String,
        actorName: String,
        isAdmin: Boolean
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can withdraw a published result."))
        }
        val cleanReason = withdrawReason.trim()
        if (cleanReason.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("A mandatory audit reason is required to withdraw a published result."))
        }
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))

        val nextVersion = recordEvaluationVersion(
            submissionId = submissionId,
            action = EvaluationVersionAction.ADMIN_UNPUBLISHED,
            actorUid = actorUid,
            actorName = actorName.ifBlank { "Administrator" },
            actorRole = "ADMIN",
            aiProvisionalMarks = current.aiProvisionalMarks,
            finalApprovedMarks = current.finalApprovedMarks,
            maxMarks = current.maxMarks.toDouble(),
            isPublished = false,
            reason = cleanReason,
            overallRemarks = current.adminReview?.overallAdminRemarks.orEmpty(),
            questionOverrides = current.adminReview?.questionOverrides.orEmpty()
        )

        val updated = current.copy(
            status = SubmissionWorkflowStatus.EVALUATED_APPROVED,
            isPublishedToStudent = false,
            publishedAtEpochMs = null,
            evaluationVersion = nextVersion,
            synced = false
        )
        dao.upsertSubmission(updated.toEntity())
        postTestReviewDao?.deleteMistakesForSubmission(submissionId)

        recordAuditLog(
            entityType = "ASSESSMENT_SUBMISSION",
            entityId = submissionId,
            action = "PUBLICATION_WITHDRAWN",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = "PUBLISHED (${current.finalApprovedMarks ?: 0.0} / ${current.maxMarks})",
            newValue = "EVALUATED_APPROVED (Hidden from Student & Parent)",
            reason = cleanReason
        )
        pushSubmissionToCloud(updated)
        Result.success(updated)
    }

    suspend fun saveAdminEvaluationReview(
        submissionId: String,
        overrides: List<AdminQuestionMarkOverride>,
        overallRemarks: String,
        publishToStudent: Boolean,
        actorUid: String,
        actorName: String,
        isAdmin: Boolean,
        modificationReason: String
    ): Result<AssessmentSubmission> = withContext(Dispatchers.IO) {
        if (!isAdmin) {
            return@withContext Result.failure(SecurityException("Only Administrator can approve marks or publish results."))
        }
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found."))
        val questions = getQuestionsForSubmission(current)
        val maxByQuestionId = questions.associate { it.id to it.maxMarks.toDouble() }

        val sanitizedOverrides = overrides.map { ov ->
            val qMax = maxByQuestionId[ov.questionId] ?: current.maxMarks.toDouble()
            ov.copy(
                finalApprovedMarks = ((ov.finalApprovedMarks.coerceIn(0.0, qMax)) * 2.0).roundToInt() / 2.0
            )
        }

        val anyOverrideFromAi = sanitizedOverrides.any { abs(it.finalApprovedMarks - it.aiProvisionalMarks) > 0.001 }
        val cleanReason = modificationReason.trim()
        if ((anyOverrideFromAi || current.isPublishedToStudent) && cleanReason.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Please enter an audit reason whenever modifying AI provisional marks or updating published marks.")
            )
        }

        val now = System.currentTimeMillis()
        val totalFinal = ((sanitizedOverrides.sumOf { it.finalApprovedMarks }) * 2.0).roundToInt() / 2.0
        val totalMax = (questions.sumOf { it.maxMarks }.takeIf { it > 0 } ?: current.maxMarks).toDouble()
        val effectivePublishedAt = if (publishToStudent) now else current.publishedAtEpochMs

        val review = AdminEvaluationReview(
            reviewerUid = actorUid,
            reviewerName = actorName.ifBlank { "Administrator" },
            reviewedAtEpochMs = now,
            publishedAtEpochMs = effectivePublishedAt,
            overallAdminRemarks = overallRemarks.trim(),
            totalFinalMarks = totalFinal.coerceIn(0.0, totalMax),
            totalMaxMarks = totalMax,
            questionOverrides = sanitizedOverrides
        )

        val versionAction = when {
            current.isPublishedToStudent && publishToStudent -> EvaluationVersionAction.ADMIN_REVISED_PUBLISHED
            publishToStudent -> EvaluationVersionAction.ADMIN_PUBLISHED
            anyOverrideFromAi -> EvaluationVersionAction.ADMIN_MODIFIED_MARKS
            else -> EvaluationVersionAction.ADMIN_APPROVED_DRAFT
        }
        val nextVersion = recordEvaluationVersion(
            submissionId = submissionId,
            action = versionAction,
            actorUid = actorUid,
            actorName = review.reviewerName,
            actorRole = "ADMIN",
            aiProvisionalMarks = current.aiProvisionalMarks,
            finalApprovedMarks = review.totalFinalMarks,
            maxMarks = totalMax,
            isPublished = publishToStudent,
            reason = cleanReason.ifBlank {
                if (publishToStudent) "Administrator approved and published official evaluation" else "Administrator saved approved draft"
            },
            overallRemarks = review.overallAdminRemarks,
            questionOverrides = sanitizedOverrides
        )

        // Original answers & uploaded sheets are strictly preserved unchanged
        val updated = current.copy(
            status = if (publishToStudent) SubmissionWorkflowStatus.PUBLISHED else SubmissionWorkflowStatus.EVALUATED_APPROVED,
            adminReview = review,
            finalApprovedMarks = review.totalFinalMarks,
            isPublishedToStudent = publishToStudent,
            publishedAtEpochMs = effectivePublishedAt,
            evaluationVersion = nextVersion,
            synced = false
        )
        dao.upsertSubmission(updated.toEntity())

        if (publishToStudent) {
            populateMistakeNotebookForPublishedSubmission(updated, questions)
        }

        recordAuditLog(
            entityType = "ASSESSMENT_SUBMISSION",
            entityId = submissionId,
            action = if (publishToStudent) "APPROVED_AND_PUBLISHED" else "APPROVED_DRAFT",
            actorUid = actorUid,
            actorRole = "ADMIN",
            previousValue = "AI Provisional: ${current.aiProvisionalMarks ?: "N/A"}, Prev Final: ${current.finalApprovedMarks ?: "None"}",
            newValue = "v$nextVersion Final Approved: ${review.totalFinalMarks} / ${review.totalMaxMarks} (Published: $publishToStudent)",
            reason = cleanReason.ifBlank { "Administrator reviewed and approved evaluation" }
        )
        pushSubmissionToCloud(updated)
        Result.success(updated)
    }

    fun observeEvaluationVersionsForSubmission(submissionId: String): Flow<List<EvaluationVersionRecord>> {
        val ptDao = postTestReviewDao ?: return flowOf(emptyList())
        return ptDao.observeVersionsForSubmission(submissionId).map { list ->
            list.map { v ->
                EvaluationVersionRecord(
                    versionId = v.versionId,
                    submissionId = v.submissionId,
                    versionNumber = v.versionNumber,
                    action = EvaluationVersionAction.fromRaw(v.action),
                    actorUid = v.actorUid,
                    actorName = v.actorName,
                    actorRole = v.actorRole,
                    aiProvisionalMarks = v.aiProvisionalMarks,
                    finalApprovedMarks = v.finalApprovedMarks,
                    maxMarks = v.maxMarks,
                    isPublished = v.isPublished,
                    reason = v.reason,
                    overallRemarks = v.overallRemarks,
                    questionOverrides = runCatching {
                        json.decodeFromString(ListSerializer(AdminQuestionMarkOverride.serializer()), v.questionOverridesJson)
                    }.getOrDefault(emptyList()),
                    timestampEpochMs = v.timestampEpochMs,
                    synced = v.synced
                )
            }
        }
    }

    fun observeAuditLogsForEntity(entityId: String): Flow<List<AcademicAuditLogItem>> =
        dao.observeAuditLogsForEntity(entityId).map { list -> list.map { it.toDomain() } }

    // =========================================================================
    // AUDIT LOGS & EVALUATION VERSIONING HELPERS
    // =========================================================================

    fun observeRecentAuditLogs(limit: Int = 150): Flow<List<AcademicAuditLogItem>> =
        dao.observeRecentAuditLogs(limit).map { list -> list.map { it.toDomain() } }

    private suspend fun recordEvaluationVersion(
        submissionId: String,
        action: EvaluationVersionAction,
        actorUid: String,
        actorName: String,
        actorRole: String,
        aiProvisionalMarks: Double?,
        finalApprovedMarks: Double?,
        maxMarks: Double,
        isPublished: Boolean,
        reason: String,
        overallRemarks: String,
        questionOverrides: List<AdminQuestionMarkOverride>
    ): Int {
        val ptDao = postTestReviewDao ?: return 1
        val nextNum = ptDao.getLatestVersionNumberSync(submissionId) + 1
        val now = System.currentTimeMillis()
        val versionId = "ev_${submissionId.take(40)}_v${nextNum}_${UUID.randomUUID().toString().take(6)}"
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val overridesJson = json.encodeToString(ListSerializer(AdminQuestionMarkOverride.serializer()), questionOverrides)
        val entity = EvaluationVersionEntity(
            versionId = versionId,
            submissionId = submissionId,
            versionNumber = nextNum,
            action = action.name,
            actorUid = actorUid.take(128),
            actorName = actorName.take(120),
            actorRole = actorRole.take(32),
            aiProvisionalMarks = aiProvisionalMarks,
            finalApprovedMarks = finalApprovedMarks,
            maxMarks = maxMarks,
            isPublished = isPublished,
            reason = reason.take(1000),
            overallRemarks = overallRemarks.take(2000),
            questionOverridesJson = overridesJson,
            timestampEpochMs = now,
            synced = false
        )
        ptDao.insertEvaluationVersion(entity)
        pushEvaluationVersionToCloud(entity)
        return nextNum
    }

    private suspend fun pushEvaluationVersionToCloud(entity: EvaluationVersionEntity) {
        val firestore = db ?: return
        if (auth?.currentUser == null) return
        runCatching {
            val ref = firestore.collection("evaluationVersions").document(entity.versionId)
            val data = mapOf(
                "versionId" to entity.versionId,
                "submissionId" to entity.submissionId,
                "versionNumber" to entity.versionNumber,
                "action" to entity.action,
                "actorUid" to entity.actorUid,
                "actorName" to entity.actorName,
                "actorRole" to entity.actorRole,
                "aiProvisionalMarks" to entity.aiProvisionalMarks,
                "finalApprovedMarks" to entity.finalApprovedMarks,
                "maxMarks" to entity.maxMarks,
                "isPublished" to entity.isPublished,
                "reason" to entity.reason,
                "overallRemarks" to entity.overallRemarks,
                "questionOverridesJson" to entity.questionOverridesJson,
                "timestampEpochMs" to entity.timestampEpochMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(data).await()
            postTestReviewDao?.markVersionSynced(entity.versionId)
        }.onFailure {
            Log.w(TAG, "Deferred evaluation version cloud sync for ${entity.versionId}: ${it.message}")
        }
    }

    private suspend fun populateMistakeNotebookForPublishedSubmission(
        sub: AssessmentSubmission,
        questions: List<AssessmentQuestion>
    ) {
        val ptDao = postTestReviewDao ?: return
        if (!sub.isPublishedToStudent || sub.status != SubmissionWorkflowStatus.PUBLISHED) return
        val aiById = sub.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
        val overrideById = sub.adminReview?.questionOverrides?.associateBy { it.questionId }.orEmpty()
        val answerById = sub.answers.associateBy { it.questionId }
        val now = System.currentTimeMillis()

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

            val existing = ptDao.getMistakeByKeySync(sub.studentUid, sub.id, q.id)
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
            ptDao.upsertMistakeEntry(
                MistakeNotebookEntryEntity(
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
            )
        }
    }

    private fun computeOriginalSubmissionChecksum(
        answers: List<StudentQuestionAnswer>,
        sheets: List<UploadedSheetPage>
    ): String {
        val canonical = json.encodeToString(ListSerializer(StudentQuestionAnswer.serializer()), answers) +
            "||" +
            json.encodeToString(ListSerializer(UploadedSheetPage.serializer()), sheets)
        return sha256Hex(canonical.toByteArray(Charsets.UTF_8))
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private suspend fun recordAuditLog(
        entityType: String,
        entityId: String,
        action: String,
        actorUid: String,
        actorRole: String,
        previousValue: String,
        newValue: String,
        reason: String
    ) {
        val now = System.currentTimeMillis()
        val logItem = AcademicAuditLogEntity(
            id = "aud_${now}_${UUID.randomUUID().toString().take(8)}",
            entityType = entityType.take(64),
            entityId = entityId.take(128),
            action = action.take(64),
            actorUid = actorUid.take(128),
            actorRole = actorRole,
            previousValue = previousValue.take(1000),
            newValue = newValue.take(1000),
            reason = reason.take(1000),
            timestampEpochMs = now,
            synced = false
        )
        dao.insertAuditLog(logItem)
        pushAuditLogToCloud(logItem)
    }

    // =========================================================================
    // BIDIRECTIONAL FIRESTORE CLOUD SYNC
    // =========================================================================

    suspend fun syncAllWithCloud(isAdmin: Boolean): Result<Int> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.success(0)
        val uid = auth?.currentUser?.uid ?: return@withContext Result.success(0)
        var syncedCount = 0
        val errors = mutableListOf<String>()

        // 1. Push unsynced local records first (each item isolated so one error never blocks submissions)
        dao.getAllScheduleTopicsSync().filter { !it.synced }.forEach { entity ->
            if (pushScheduleTopicToCloud(entity.toDomain())) syncedCount++
        }
        if (isAdmin) {
            dao.getAllDailyTestsSync().filter { !it.synced }.forEach { entity ->
                if (pushDailyTestToCloud(entity.toDomain())) syncedCount++
            }
            dao.getAllFormalExamsSync().filter { !it.synced }.forEach { entity ->
                if (pushFormalExamToCloud(entity.toDomain())) syncedCount++
            }
        } else {
            dao.getAllDailyTestsSync()
                .filter { !it.synced && it.configuredByAdminUid == "auto_schedule_engine" }
                .forEach { entity ->
                    if (pushDailyTestToCloud(entity.toDomain())) syncedCount++
                }
        }
        dao.getUnsyncedSubmissionsSync().forEach { entity ->
            runCatching { pushSubmissionToCloudOrThrow(entity.toDomain()) }
                .onSuccess { syncedCount++ }
                .onFailure { err ->
                    Log.w(TAG, "Push submission ${entity.id} failed: ${err.message}")
                    errors.add("Upload submission ${entity.receiptCode.ifBlank { entity.id }}: ${err.localizedMessage ?: err.javaClass.simpleName}")
                }
        }
        dao.getUnsyncedAuditLogsSync().forEach { entity ->
            if (pushAuditLogToCloud(entity)) syncedCount++
        }

        // 2. Pull Daily Academic Schedules
        runCatching {
            val scheduleDocs = if (isAdmin) {
                firestore.collection("academicSchedules").get().await().documents
            } else {
                val allDocs = firestore.collection("academicSchedules")
                    .whereEqualTo("assignedStudentUid", "ALL").get().await().documents
                val mineDocs = firestore.collection("academicSchedules")
                    .whereEqualTo("assignedStudentUid", uid).get().await().documents
                (allDocs + mineDocs).distinctBy { it.id }
            }
            scheduleDocs.mapNotNull { doc -> parseScheduleTopicFromDoc(doc.id, doc.data) }
                .forEach { remote ->
                    val local = dao.getScheduleTopicByIdSync(remote.id)
                    if (local == null || remote.lastModifiedAtEpochMs >= local.lastModifiedAtEpochMs) {
                        dao.upsertScheduleTopic(remote.copy(synced = true).toEntity())
                        syncedCount++
                    }
                }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Pull academicSchedules failed: ${err.message}")
        }

        // 3. Pull Daily Theory Tests & self-heal any local student auto-generated tests missing in cloud
        runCatching {
            val testDocs = firestore.collection("dailyTheoryTests").get().await().documents
            val remoteTestIds = testDocs.map { it.id }.toSet()
            testDocs.mapNotNull { doc -> parseDailyTestFromDoc(doc.id, doc.data) }
                .forEach { remote ->
                    dao.upsertDailyTest(remote.copy(synced = true).toEntity())
                    syncedCount++
                }
            if (!isAdmin) {
                dao.getAllDailyTestsSync()
                    .filter { it.id !in remoteTestIds && it.configuredByAdminUid == "auto_schedule_engine" }
                    .forEach { missing ->
                        if (pushDailyTestToCloud(missing.toDomain())) syncedCount++
                    }
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Pull dailyTheoryTests failed: ${err.message}")
        }

        // 4. Pull Formal Examinations
        runCatching {
            val examDocs = if (isAdmin) {
                firestore.collection("formalExaminations").get().await().documents
            } else {
                firestore.collection("formalExaminations")
                    .whereIn("lifecycleState", listOf("SCHEDULED", "PUBLISHED", "REOPENED", "CANCELLED"))
                    .get().await().documents
            }
            examDocs.mapNotNull { doc -> parseFormalExamFromDoc(doc.id, doc.data) }
                .forEach { remote ->
                    val local = dao.getFormalExamByIdSync(remote.id)
                    if (local == null || remote.updatedAtEpochMs >= local.updatedAtEpochMs) {
                        dao.upsertFormalExam(remote.copy(synced = true).toEntity())
                        syncedCount++
                    }
                }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Pull formalExaminations failed: ${err.message}")
        }

        // 5. Pull Assessment Submissions & self-heal any local student submissions missing in Firestore
        runCatching {
            val subDocs = if (isAdmin) {
                firestore.collection("assessmentSubmissions").get().await().documents
            } else {
                firestore.collection("assessmentSubmissions")
                    .whereEqualTo("studentUid", uid)
                    .get().await().documents
            }
            val remoteSubIds = subDocs.map { it.id }.toSet()
            subDocs.mapNotNull { doc -> parseSubmissionFromDoc(doc.id, doc.data) }
                .forEach { remote ->
                    val local = dao.getSubmissionByIdSync(remote.id)
                    if (local == null || remote.isPublishedToStudent || remote.status.ordinal >= SubmissionWorkflowStatus.fromRaw(local.status).ordinal) {
                        dao.upsertSubmission(remote.copy(synced = true).toEntity())
                        syncedCount++
                    }
                }
            // Self-healing reconciliation: if a student submission exists locally but is missing in Firestore, push it now!
            if (!isAdmin) {
                val localMine = dao.getAllSubmissionsSync().filter {
                    it.studentUid == uid || it.studentUid == "local_student"
                }
                localMine.filter { it.id !in remoteSubIds }.forEach { missing ->
                    runCatching { pushSubmissionToCloudOrThrow(missing.toDomain()) }
                        .onSuccess { syncedCount++ }
                        .onFailure { err ->
                            Log.w(TAG, "Self-heal push submission ${missing.id} failed: ${err.message}")
                            errors.add("Sync ${missing.receiptCode.ifBlank { missing.id }}: ${err.localizedMessage ?: err.javaClass.simpleName}")
                        }
                }
                // Always backfill Firestore sheetBlobs for all submitted student papers (so Admin can view sheets & run AI)
                val ctx = appContext
                if (ctx != null) {
                    localMine.filter { it.status != SubmissionWorkflowStatus.IN_PROGRESS.name }.forEach { entity ->
                        runCatching {
                            val dom = entity.toDomain()
                            if (FirestoreSheetBlobStore.collectUniquePages(dom).isNotEmpty()) {
                                val res = FirestoreSheetBlobStore.uploadSubmissionSheetBlobs(ctx, firestore, dom, uid)
                                if (res.uploadedOrVerifiedCount > 0) syncedCount++
                            }
                        }
                    }
                }
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Pull assessmentSubmissions failed: ${err.message}")
            errors.add("Submissions sync: ${err.localizedMessage ?: err.javaClass.simpleName}")
        }

        // 6. Pull Audit Logs (Admin only)
        if (isAdmin) {
            runCatching {
                val logDocs = firestore.collection("academicAuditLogs").get().await().documents
                logDocs.mapNotNull { doc -> parseAuditLogFromDoc(doc.id, doc.data) }
                    .forEach { remote ->
                        dao.insertAuditLog(remote)
                        syncedCount++
                    }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Pull academicAuditLogs failed: ${err.message}")
            }
        }

        if (errors.isNotEmpty() && syncedCount == 0) {
            Result.failure(IllegalStateException(errors.first()))
        } else {
            Result.success(syncedCount)
        }
    }

    /**
     * Explicit student-triggered sync to push a submitted Daily Theory Test / Formal Exam
     * and its question paper immediately to Firestore for Admin AI evaluation & review.
     */
    suspend fun syncSubmissionToAdminNow(submissionId: String): Result<String> = withContext(Dispatchers.IO) {
        val current = dao.getSubmissionByIdSync(submissionId)?.toDomain()
            ?: return@withContext Result.failure(IllegalArgumentException("Submission not found locally."))
        val firestore = db
            ?: return@withContext Result.failure(IllegalStateException("Cloud database is not initialized."))
        val signedUid = auth?.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Please sign in with your student account to sync with Admin Portal."))
        return@withContext runCatching {
            if (current.assessmentKind == AssessmentKind.DAILY_THEORY_TEST) {
                dao.getDailyTestByIdSync(current.assessmentId)?.toDomain()?.let { test ->
                    pushDailyTestToCloud(test)
                }
            }
            pushSubmissionToCloudOrThrow(current)
            val ctx = appContext
            val blobRes = if (ctx != null) {
                FirestoreSheetBlobStore.uploadSubmissionSheetBlobs(ctx, firestore, current, signedUid)
            } else {
                SheetBlobSyncResult(0, 0, 0)
            }
            if (blobRes.totalSheets > 0 && blobRes.uploadedOrVerifiedCount == 0) {
                val detail = blobRes.lastError ?: "Local sheet files not found on this device"
                throw IllegalStateException("Submission metadata synced, but handwritten sheets could not upload: $detail")
            }
            val code = current.receiptCode.ifBlank { current.id }
            if (blobRes.totalSheets > 0) {
                "Submission $code & ${blobRes.uploadedOrVerifiedCount}/${blobRes.totalSheets} handwritten sheet(s) synced to Admin Portal!"
            } else {
                "Submission $code synced to Admin Portal for AI evaluation & review."
            }
        }
    }

    /**
     * Strictly read-only sync for an actively linked Parent/Guardian phone.
     * Pulls assigned schedules, daily tests, formal exams, and ONLY Admin-approved PUBLISHED submissions
     * matching Firestore Security Rules (zero access to unpublished AI marks or drafts).
     */
    suspend fun syncLinkedStudentAcademicDataForParent(
        linkedStudentUids: List<String>
    ): Result<Int> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.success(0)
        val cleanStudentUids = linkedStudentUids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanStudentUids.isEmpty()) return@withContext Result.success(0)
        var syncedCount = 0

        try {
            // 1. Pull Daily Academic Schedules (ALL + each linked child)
            val allScheduleDocs = runCatching {
                firestore.collection("academicSchedules")
                    .whereEqualTo("assignedStudentUid", "ALL").get().await().documents
            }.getOrDefault(emptyList())
            val childScheduleDocs = cleanStudentUids.flatMap { childUid ->
                runCatching {
                    firestore.collection("academicSchedules")
                        .whereEqualTo("assignedStudentUid", childUid).get().await().documents
                }.getOrDefault(emptyList())
            }
            (allScheduleDocs + childScheduleDocs).distinctBy { it.id }
                .mapNotNull { doc -> parseScheduleTopicFromDoc(doc.id, doc.data) }
                .forEach { remote ->
                    val local = dao.getScheduleTopicByIdSync(remote.id)
                    if (local == null || remote.lastModifiedAtEpochMs >= local.lastModifiedAtEpochMs) {
                        dao.upsertScheduleTopic(remote.copy(synced = true).toEntity())
                        syncedCount++
                    }
                }

            // 2. Pull Daily Theory Tests
            val testDocs = runCatching {
                firestore.collection("dailyTheoryTests").get().await().documents
            }.getOrDefault(emptyList())
            testDocs.mapNotNull { doc -> parseDailyTestFromDoc(doc.id, doc.data) }
                .forEach { remote ->
                    dao.upsertDailyTest(remote.copy(synced = true).toEntity())
                    syncedCount++
                }

            // 3. Pull Formal Examinations (scheduled/published/reopened/cancelled)
            val examDocs = runCatching {
                firestore.collection("formalExaminations")
                    .whereIn("lifecycleState", listOf("SCHEDULED", "PUBLISHED", "REOPENED", "CANCELLED"))
                    .get().await().documents
            }.getOrDefault(emptyList())
            examDocs.mapNotNull { doc -> parseFormalExamFromDoc(doc.id, doc.data) }
                .forEach { remote ->
                    val local = dao.getFormalExamByIdSync(remote.id)
                    if (local == null || remote.updatedAtEpochMs >= local.updatedAtEpochMs) {
                        dao.upsertFormalExam(remote.copy(synced = true).toEntity())
                        syncedCount++
                    }
                }

            // 4. Pull ONLY Admin-approved PUBLISHED Assessment Submissions for each linked child
            cleanStudentUids.forEach { childUid ->
                val subDocs = runCatching {
                    firestore.collection("assessmentSubmissions")
                        .whereEqualTo("studentUid", childUid)
                        .whereEqualTo("isPublishedToStudent", true)
                        .whereEqualTo("status", SubmissionWorkflowStatus.PUBLISHED.name)
                        .get().await().documents
                }.getOrDefault(emptyList())
                subDocs.mapNotNull { doc -> parseSubmissionFromDoc(doc.id, doc.data) }
                    .forEach { remote ->
                        dao.upsertSubmission(remote.copy(synced = true).toEntity())
                        syncedCount++
                    }
            }

            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Parent academic sync partial: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Real-time Firestore listener so Admin schedules, Student submissions, and Admin-published marks
     * appear live across Admin, Student, and Parent phones without manual reloads.
     */
    fun observeCloudAcademicRealtime(
        isAdmin: Boolean,
        linkedStudentUidsForParent: List<String> = emptyList()
    ): Flow<Unit> = callbackFlow {
        val firestore = db
        val uid = auth?.currentUser?.uid
        if (firestore == null || uid.isNullOrBlank()) {
            trySend(Unit)
            close()
            return@callbackFlow
        }

        val registrations = mutableListOf<ListenerRegistration>()
        val isParentMode = !isAdmin && linkedStudentUidsForParent.isNotEmpty()

        fun upsertSchedules(docs: List<com.google.firebase.firestore.DocumentSnapshot>) {
            val parsed = docs.mapNotNull { doc -> parseScheduleTopicFromDoc(doc.id, doc.data) }
            if (parsed.isNotEmpty()) {
                launch(Dispatchers.IO) {
                    parsed.forEach { remote ->
                        runCatching {
                            val local = dao.getScheduleTopicByIdSync(remote.id)
                            if (local == null || remote.lastModifiedAtEpochMs >= local.lastModifiedAtEpochMs) {
                                dao.upsertScheduleTopic(remote.copy(synced = true).toEntity())
                            }
                        }
                    }
                    trySend(Unit)
                }
            }
        }

        fun upsertSubmissions(docs: List<com.google.firebase.firestore.DocumentSnapshot>) {
            val parsed = docs.mapNotNull { doc -> parseSubmissionFromDoc(doc.id, doc.data) }
            if (parsed.isNotEmpty()) {
                launch(Dispatchers.IO) {
                    parsed.forEach { remote ->
                        runCatching {
                            val local = dao.getSubmissionByIdSync(remote.id)
                            if (local == null || remote.isPublishedToStudent || remote.status.ordinal >= SubmissionWorkflowStatus.fromRaw(local.status).ordinal) {
                                dao.upsertSubmission(remote.copy(synced = true).toEntity())
                            }
                        }
                    }
                    trySend(Unit)
                }
            }
        }

        if (isAdmin) {
            registrations += firestore.collection("academicSchedules").addSnapshotListener { snap, err ->
                if (err != null) Log.w(TAG, "Realtime academicSchedules(admin): ${err.message}")
                snap?.documents?.let(::upsertSchedules)
            }
            registrations += firestore.collection("assessmentSubmissions").addSnapshotListener { snap, err ->
                if (err != null) Log.w(TAG, "Realtime assessmentSubmissions(admin): ${err.message}")
                snap?.documents?.let(::upsertSubmissions)
            }
            registrations += firestore.collection("dailyTheoryTests").addSnapshotListener { snap, err ->
                if (err != null) Log.w(TAG, "Realtime dailyTheoryTests(admin): ${err.message}")
                val list = snap?.documents?.mapNotNull { parseDailyTestFromDoc(it.id, it.data) }.orEmpty()
                if (list.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        list.forEach { remote -> runCatching { dao.upsertDailyTest(remote.copy(synced = true).toEntity()) } }
                        trySend(Unit)
                    }
                }
            }
            registrations += firestore.collection("formalExaminations").addSnapshotListener { snap, err ->
                if (err != null) Log.w(TAG, "Realtime formalExaminations(admin): ${err.message}")
                val list = snap?.documents?.mapNotNull { parseFormalExamFromDoc(it.id, it.data) }.orEmpty()
                if (list.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        list.forEach { remote -> runCatching { dao.upsertFormalExam(remote.copy(synced = true).toEntity()) } }
                        trySend(Unit)
                    }
                }
            }
        } else if (isParentMode) {
            registrations += firestore.collection("academicSchedules")
                .whereEqualTo("assignedStudentUid", "ALL")
                .addSnapshotListener { snap, err ->
                    if (err != null) Log.w(TAG, "Realtime academicSchedules(parent ALL): ${err.message}")
                    snap?.documents?.let(::upsertSchedules)
                }
            linkedStudentUidsForParent.distinct().take(10).forEach { childUid ->
                registrations += firestore.collection("academicSchedules")
                    .whereEqualTo("assignedStudentUid", childUid)
                    .addSnapshotListener { snap, err ->
                        if (err != null) Log.w(TAG, "Realtime academicSchedules(parent child): ${err.message}")
                        snap?.documents?.let(::upsertSchedules)
                    }
                registrations += firestore.collection("assessmentSubmissions")
                    .whereEqualTo("studentUid", childUid)
                    .whereEqualTo("isPublishedToStudent", true)
                    .whereEqualTo("status", SubmissionWorkflowStatus.PUBLISHED.name)
                    .addSnapshotListener { snap, err ->
                        if (err != null) Log.w(TAG, "Realtime assessmentSubmissions(parent): ${err.message}")
                        snap?.documents?.let(::upsertSubmissions)
                    }
            }
        } else {
            // Student mode
            registrations += firestore.collection("academicSchedules")
                .whereEqualTo("assignedStudentUid", "ALL")
                .addSnapshotListener { snap, err ->
                    if (err != null) Log.w(TAG, "Realtime academicSchedules(student ALL): ${err.message}")
                    snap?.documents?.let(::upsertSchedules)
                }
            registrations += firestore.collection("academicSchedules")
                .whereEqualTo("assignedStudentUid", uid)
                .addSnapshotListener { snap, err ->
                    if (err != null) Log.w(TAG, "Realtime academicSchedules(student): ${err.message}")
                    snap?.documents?.let(::upsertSchedules)
                }
            registrations += firestore.collection("assessmentSubmissions")
                .whereEqualTo("studentUid", uid)
                .addSnapshotListener { snap, err ->
                    if (err != null) Log.w(TAG, "Realtime assessmentSubmissions(student): ${err.message}")
                    snap?.documents?.let(::upsertSubmissions)
                }
            registrations += firestore.collection("dailyTheoryTests")
                .addSnapshotListener { snap, err ->
                    if (err != null) Log.w(TAG, "Realtime dailyTheoryTests(student): ${err.message}")
                    val list = snap?.documents?.mapNotNull { parseDailyTestFromDoc(it.id, it.data) }.orEmpty()
                    if (list.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            list.forEach { remote -> runCatching { dao.upsertDailyTest(remote.copy(synced = true).toEntity()) } }
                            trySend(Unit)
                        }
                    }
                }
        }

        awaitClose {
            registrations.forEach { reg -> runCatching { reg.remove() } }
        }
    }

    private suspend fun pushScheduleTopicToCloud(topic: DailyScheduleTopic): Boolean {
        val firestore = db ?: return false
        if (auth?.currentUser == null) return false
        return runCatching {
            val ref = firestore.collection("academicSchedules").document(topic.id)
            val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
            val data = mutableMapOf<String, Any?>(
                "scheduledDateEpochDay" to topic.scheduledDateEpochDay,
                "subjectId" to topic.subjectId,
                "subjectName" to topic.subjectName,
                "chapterTitle" to topic.chapterTitle,
                "topicTitle" to topic.topicTitle,
                "subtopics" to topic.subtopics,
                "expectedMinutes" to topic.expectedMinutes,
                "isMandatory" to topic.isMandatory,
                "status" to topic.status.name,
                "completedAtEpochMs" to topic.completedAtEpochMs,
                "completedByUid" to topic.completedByUid,
                "lastModifiedAtEpochMs" to topic.lastModifiedAtEpochMs,
                "lastModifiedByUid" to topic.lastModifiedByUid,
                "lastModificationReason" to topic.lastModificationReason,
                "reminderEnabled" to topic.reminderEnabled,
                "reminderHour" to topic.reminderHour,
                "reminderMinute" to topic.reminderMinute,
                "orderIndex" to topic.orderIndex,
                "assignedStudentUid" to topic.assignedStudentUid,
                "createdByAdminUid" to topic.createdByAdminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!exists) {
                data["createdAt"] = FieldValue.serverTimestamp()
                ref.set(data).await()
            } else {
                ref.set(data, SetOptions.merge()).await()
            }
            dao.markScheduleTopicsSynced(listOf(topic.id))
            true
        }.getOrElse {
            Log.w(TAG, "Deferred schedule sync for ${topic.id}: ${it.message}")
            false
        }
    }

    private suspend fun pushDailyTestToCloud(test: DailyTheoryTest): Boolean {
        val firestore = db ?: return false
        if (auth?.currentUser == null) return false
        return runCatching {
            val ref = firestore.collection("dailyTheoryTests").document(test.id)
            val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
            val data = mutableMapOf<String, Any?>(
                "scheduledDateEpochDay" to test.scheduledDateEpochDay,
                "title" to test.title.take(200).ifBlank { "Daily Theory Assessment" },
                "subjectNames" to test.subjectNames.take(20),
                "topicIds" to test.topicIds.take(50),
                "topicTitles" to test.topicTitles.take(50),
                "totalMarks" to test.totalMarks.coerceIn(1, 300),
                "passingMarks" to test.passingMarks.coerceIn(0, test.totalMarks.coerceIn(1, 300)),
                "durationMinutes" to test.durationMinutes.coerceIn(5, 300),
                "questionCount" to test.questionCount.coerceIn(1, 40),
                "instructions" to test.instructions.take(4000),
                "questions" to test.questions.take(40).map { it.toMap() },
                "configuredByAdminUid" to test.configuredByAdminUid.take(128),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!exists) {
                data["createdAt"] = FieldValue.serverTimestamp()
                ref.set(data).await()
            } else if (test.configuredByAdminUid != "auto_schedule_engine") {
                ref.set(data, SetOptions.merge()).await()
            }
            dao.markDailyTestSynced(test.id)
            true
        }.getOrElse {
            Log.w(TAG, "Deferred daily test sync for ${test.id}: ${it.message}")
            false
        }
    }

    private suspend fun pushFormalExamToCloud(exam: FormalExamination): Boolean {
        val firestore = db ?: return false
        if (auth?.currentUser == null) return false
        return runCatching {
            val ref = firestore.collection("formalExaminations").document(exam.id)
            val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
            val data = mutableMapOf<String, Any?>(
                "title" to exam.title,
                "subjectId" to exam.subjectId,
                "subjectName" to exam.subjectName,
                "examDateEpochDay" to exam.examDateEpochDay,
                "windowStartEpochMs" to exam.windowStartEpochMs,
                "windowEndEpochMs" to exam.windowEndEpochMs,
                "durationMinutes" to exam.durationMinutes,
                "maxMarks" to exam.maxMarks,
                "passingMarks" to exam.passingMarks,
                "instructions" to exam.instructions,
                "questions" to exam.questions.map { it.toMap() },
                "lifecycleState" to exam.lifecycle.name,
                "statusReason" to exam.statusReason,
                "allowRetakeForUids" to exam.allowRetakeForUids,
                "createdByAdminUid" to exam.createdByAdminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!exists) {
                data["createdAt"] = FieldValue.serverTimestamp()
                ref.set(data).await()
            } else {
                ref.set(data, SetOptions.merge()).await()
            }
            dao.markFormalExamSynced(exam.id)
            true
        }.getOrElse {
            Log.w(TAG, "Deferred formal exam sync for ${exam.id}: ${it.message}")
            false
        }
    }

    private suspend fun ensureSubmissionSheetsUploaded(submission: AssessmentSubmission): AssessmentSubmission {
        val signedUid = auth?.currentUser?.uid ?: return submission
        val firebaseStorage = storage ?: return submission
        if (submission.studentUid != signedUid && submission.studentUid != "local_student") {
            return submission
        }

        suspend fun uploadPageIfNeeded(page: UploadedSheetPage): UploadedSheetPage {
            if (page.downloadUrl.isNotBlank() || page.localUri.isBlank()) return page
            return runCatching {
                val uri = Uri.parse(page.localUri)
                val path = page.storagePath.ifBlank {
                    "assessmentSheets/$signedUid/${submission.id}/${System.currentTimeMillis()}_${page.fileName}"
                }
                val ref = firebaseStorage.reference.child(path)
                ref.putFile(uri).await()
                val dl = ref.downloadUrl.await().toString()
                page.copy(storagePath = path, downloadUrl = dl)
            }.getOrDefault(page)
        }

        val updatedGeneral = submission.uploadedSheets.map { uploadPageIfNeeded(it) }
        val updatedAnswers = submission.answers.map { ans ->
            if (ans.attachedPages.none { it.downloadUrl.isBlank() && it.localUri.isNotBlank() }) {
                ans
            } else {
                ans.copy(attachedPages = ans.attachedPages.map { uploadPageIfNeeded(it) })
            }
        }
        return if (updatedGeneral == submission.uploadedSheets && updatedAnswers == submission.answers) {
            submission
        } else {
            submission.copy(uploadedSheets = updatedGeneral, answers = updatedAnswers)
        }
    }

    private suspend fun pushSubmissionToCloud(submission: AssessmentSubmission): Boolean {
        return runCatching {
            pushSubmissionToCloudOrThrow(submission)
            true
        }.getOrElse {
            Log.w(TAG, "Deferred submission sync for ${submission.id}: ${it.message}")
            false
        }
    }

    private suspend fun pushSubmissionToCloudOrThrow(submission: AssessmentSubmission) {
        val firestore = db ?: throw IllegalStateException("Cloud database unavailable.")
        val signedUid = auth?.currentUser?.uid ?: throw IllegalStateException("Not signed in to Firebase.")
        val ref = firestore.collection("assessmentSubmissions").document(submission.id)
        val remoteSnap = runCatching { ref.get().await() }.getOrNull()
        val exists = remoteSnap?.exists() == true
        val remoteStatus = remoteSnap?.getString("status")

        // If creating a new submission or updating an IN_PROGRESS draft, ensure handwritten sheets have Storage downloadUrls
        val readySub = if (!exists || remoteStatus == SubmissionWorkflowStatus.IN_PROGRESS.name) {
            val uploaded = ensureSubmissionSheetsUploaded(submission)
            if (uploaded != submission) {
                dao.upsertSubmission(uploaded.toEntity())
            }
            uploaded
        } else {
            submission
        }

        val effectiveStudentUid = if (readySub.studentUid == "local_student" || readySub.studentUid.isBlank()) {
            signedUid
        } else {
            readySub.studentUid
        }

        val safeAiMarks = readySub.aiProvisionalMarks?.takeIf { it.isFinite() }
        val safeFinalMarks = readySub.finalApprovedMarks?.takeIf { it.isFinite() }
        val aiEvalMap = readySub.aiEvaluation?.let {
            mapOf("json" to json.encodeToString(AssessmentAiEvaluationReport.serializer(), it))
        }
        val adminReviewMap = readySub.adminReview?.let {
            mapOf("json" to json.encodeToString(AdminEvaluationReview.serializer(), it))
        }

        if (!exists) {
            val createStatus = when (readySub.status) {
                SubmissionWorkflowStatus.IN_PROGRESS,
                SubmissionWorkflowStatus.SUBMITTED,
                SubmissionWorkflowStatus.UNDER_EVALUATION,
                SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL -> readySub.status.name
                else -> SubmissionWorkflowStatus.SUBMITTED.name
            }
            val createData = mutableMapOf<String, Any?>(
                "assessmentKind" to readySub.assessmentKind.name,
                "assessmentId" to readySub.assessmentId.take(128),
                "assessmentTitle" to readySub.assessmentTitle.take(200).ifBlank { "MBBS Assessment" },
                "subjectName" to readySub.subjectName.take(100).ifBlank { "MBBS Theory" },
                "scheduledDateEpochDay" to readySub.scheduledDateEpochDay.coerceAtLeast(0L),
                "studentUid" to effectiveStudentUid.take(128),
                "studentName" to readySub.studentName.take(100).ifBlank { "MBBS Student" },
                "attemptNumber" to readySub.attemptNumber.coerceIn(1, 50),
                "status" to createStatus,
                "startedAtEpochMs" to readySub.startedAtEpochMs.coerceAtLeast(0L),
                "submittedAtEpochMs" to readySub.submittedAtEpochMs,
                "receiptCode" to readySub.receiptCode.take(64),
                "answers" to readySub.answers.take(60).map { ans ->
                    mapOf(
                        "questionId" to ans.questionId,
                        "typedAnswer" to ans.typedAnswer,
                        "lastSavedAtEpochMs" to ans.lastSavedAtEpochMs,
                        "attachedPages" to ans.attachedPages.map { it.toMap() }
                    )
                },
                "uploadedSheets" to readySub.uploadedSheets.take(60).map { it.toMap() },
                "aiEvaluation" to aiEvalMap,
                "adminReview" to null,
                "maxMarks" to readySub.maxMarks.coerceIn(1, 500),
                "aiProvisionalMarks" to safeAiMarks,
                "finalApprovedMarks" to null,
                "isPublishedToStudent" to false,
                "originalSubmissionChecksum" to readySub.originalSubmissionChecksum.take(128),
                "evaluationVersion" to readySub.evaluationVersion,
                "publishedAtEpochMs" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(createData).await()
        } else {
            val isAdminReviewUpdate = signedUid != effectiveStudentUid ||
                readySub.adminReview != null ||
                readySub.isPublishedToStudent ||
                readySub.status in listOf(
                    SubmissionWorkflowStatus.REJECTED_FOR_REVALUATION,
                    SubmissionWorkflowStatus.EVALUATED_APPROVED,
                    SubmissionWorkflowStatus.PUBLISHED
                )

            if (isAdminReviewUpdate) {
                // Tier 1 (Admin review / AI re-run / publish): strictly touch only admin-allowed fields
                val adminPatch = mutableMapOf<String, Any?>(
                    "status" to readySub.status.name,
                    "aiEvaluation" to aiEvalMap,
                    "adminReview" to adminReviewMap,
                    "evaluationVersion" to readySub.evaluationVersion,
                    "publishedAtEpochMs" to readySub.publishedAtEpochMs,
                    "aiProvisionalMarks" to safeAiMarks,
                    "finalApprovedMarks" to safeFinalMarks,
                    "isPublishedToStudent" to readySub.isPublishedToStudent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(adminPatch).await()
            } else if (remoteStatus == SubmissionWorkflowStatus.IN_PROGRESS.name) {
                // Tier 2 (Student updating IN_PROGRESS draft or finalizing SUBMITTED)
                val studentPatch = mutableMapOf<String, Any?>(
                    "answers" to readySub.answers.take(60).map { ans ->
                        mapOf(
                            "questionId" to ans.questionId,
                            "typedAnswer" to ans.typedAnswer,
                            "lastSavedAtEpochMs" to ans.lastSavedAtEpochMs,
                            "attachedPages" to ans.attachedPages.map { it.toMap() }
                        )
                    },
                    "uploadedSheets" to readySub.uploadedSheets.take(60).map { it.toMap() },
                    "originalSubmissionChecksum" to readySub.originalSubmissionChecksum.take(128),
                    "status" to readySub.status.name,
                    "submittedAtEpochMs" to readySub.submittedAtEpochMs,
                    "receiptCode" to readySub.receiptCode.take(64),
                    "aiEvaluation" to aiEvalMap,
                    "aiProvisionalMarks" to safeAiMarks,
                    "evaluationVersion" to readySub.evaluationVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(studentPatch).await()
            } else if (remoteStatus == SubmissionWorkflowStatus.SUBMITTED.name ||
                remoteStatus == SubmissionWorkflowStatus.UNDER_EVALUATION.name
            ) {
                // Tier 3 (Student client attaching AI provisional result after submit): never touch answers/sheets
                val aiPatch = mutableMapOf<String, Any?>(
                    "status" to readySub.status.name,
                    "aiEvaluation" to aiEvalMap,
                    "aiProvisionalMarks" to safeAiMarks,
                    "evaluationVersion" to readySub.evaluationVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(aiPatch).await()
            } else {
                // Already synced in Firestore at AI_EVALUATED_PROVISIONAL / EVALUATED_APPROVED / PUBLISHED
                dao.markSubmissionSynced(submission.id)
                val ctx = appContext
                if (ctx != null && signedUid == effectiveStudentUid) {
                    runCatching {
                        FirestoreSheetBlobStore.uploadSubmissionSheetBlobs(ctx, firestore, readySub, effectiveStudentUid)
                    }
                }
                return
            }
        }
        dao.markSubmissionSynced(submission.id)
        val ctx = appContext
        if (ctx != null && signedUid == effectiveStudentUid) {
            runCatching {
                FirestoreSheetBlobStore.uploadSubmissionSheetBlobs(ctx, firestore, readySub, effectiveStudentUid)
            }
        }
    }

    private suspend fun pushAuditLogToCloud(log: AcademicAuditLogEntity): Boolean {
        val firestore = db ?: return false
        val signedUid = auth?.currentUser?.uid ?: return false
        return runCatching {
            val ref = firestore.collection("academicAuditLogs").document(log.id)
            val data = mapOf(
                "entityType" to log.entityType,
                "entityId" to log.entityId,
                "action" to log.action,
                "actorUid" to signedUid,
                "actorRole" to log.actorRole,
                "previousValue" to log.previousValue,
                "newValue" to log.newValue,
                "reason" to log.reason,
                "timestampEpochMs" to log.timestampEpochMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(data).await()
            dao.markAuditLogsSynced(listOf(log.id))
            true
        }.getOrElse {
            Log.w(TAG, "Deferred audit log sync for ${log.id}: ${it.message}")
            false
        }
    }

    // =========================================================================
    // SERIALIZATION & DOCUMENT MAPPERS
    // =========================================================================

    private fun DailyScheduleTopicEntity.toDomain(): DailyScheduleTopic = DailyScheduleTopic(
        id = id,
        scheduledDateEpochDay = scheduledDateEpochDay,
        subjectId = subjectId,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        topicTitle = topicTitle,
        subtopics = decodeStringList(subtopicsJson),
        expectedMinutes = expectedMinutes,
        isMandatory = isMandatory,
        status = ScheduleTopicStatus.fromRaw(status),
        completedAtEpochMs = completedAtEpochMs,
        completedByUid = completedByUid,
        lastModifiedAtEpochMs = lastModifiedAtEpochMs,
        lastModifiedByUid = lastModifiedByUid,
        lastModificationReason = lastModificationReason,
        reminderEnabled = reminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        orderIndex = orderIndex,
        assignedStudentUid = assignedStudentUid,
        createdByAdminUid = createdByAdminUid,
        synced = synced
    )

    private fun DailyScheduleTopic.toEntity(): DailyScheduleTopicEntity = DailyScheduleTopicEntity(
        id = id,
        scheduledDateEpochDay = scheduledDateEpochDay,
        subjectId = subjectId,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        topicTitle = topicTitle,
        subtopicsJson = json.encodeToString(ListSerializer(String.serializer()), subtopics),
        expectedMinutes = expectedMinutes,
        isMandatory = isMandatory,
        status = status.name,
        completedAtEpochMs = completedAtEpochMs,
        completedByUid = completedByUid,
        lastModifiedAtEpochMs = lastModifiedAtEpochMs,
        lastModifiedByUid = lastModifiedByUid,
        lastModificationReason = lastModificationReason,
        reminderEnabled = reminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        orderIndex = orderIndex,
        assignedStudentUid = assignedStudentUid,
        createdByAdminUid = createdByAdminUid,
        synced = synced
    )

    private fun DailyTheoryTestEntity.toDomain(): DailyTheoryTest = DailyTheoryTest(
        id = id,
        scheduledDateEpochDay = scheduledDateEpochDay,
        title = title,
        subjectNames = decodeStringList(subjectNamesJson),
        topicIds = decodeStringList(topicIdsJson),
        topicTitles = decodeStringList(topicTitlesJson),
        totalMarks = totalMarks,
        passingMarks = passingMarks,
        durationMinutes = durationMinutes,
        questionCount = questionCount,
        instructions = instructions,
        questions = runCatching { json.decodeFromString(ListSerializer(AssessmentQuestion.serializer()), questionsJson) }.getOrDefault(emptyList()),
        configuredByAdminUid = configuredByAdminUid,
        createdAtEpochMs = createdAtEpochMs,
        synced = synced
    )

    private fun DailyTheoryTest.toEntity(): DailyTheoryTestEntity = DailyTheoryTestEntity(
        id = id,
        scheduledDateEpochDay = scheduledDateEpochDay,
        title = title,
        subjectNamesJson = json.encodeToString(ListSerializer(String.serializer()), subjectNames),
        topicIdsJson = json.encodeToString(ListSerializer(String.serializer()), topicIds),
        topicTitlesJson = json.encodeToString(ListSerializer(String.serializer()), topicTitles),
        totalMarks = totalMarks,
        passingMarks = passingMarks,
        durationMinutes = durationMinutes,
        questionCount = questionCount,
        instructions = instructions,
        questionsJson = json.encodeToString(ListSerializer(AssessmentQuestion.serializer()), questions),
        configuredByAdminUid = configuredByAdminUid,
        createdAtEpochMs = createdAtEpochMs,
        synced = synced
    )

    private fun FormalExaminationEntity.toDomain(): FormalExamination = FormalExamination(
        id = id,
        title = title,
        subjectId = subjectId,
        subjectName = subjectName,
        examDateEpochDay = examDateEpochDay,
        windowStartEpochMs = windowStartEpochMs,
        windowEndEpochMs = windowEndEpochMs,
        durationMinutes = durationMinutes,
        maxMarks = maxMarks,
        passingMarks = passingMarks,
        instructions = instructions,
        questions = runCatching { json.decodeFromString(ListSerializer(AssessmentQuestion.serializer()), questionsJson) }.getOrDefault(emptyList()),
        lifecycle = FormalExamLifecycle.fromRaw(lifecycleState),
        statusReason = statusReason,
        allowRetakeForUids = decodeStringList(allowRetakeUidsJson),
        createdByAdminUid = createdByAdminUid,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        synced = synced
    )

    private fun FormalExamination.toEntity(): FormalExaminationEntity = FormalExaminationEntity(
        id = id,
        title = title,
        subjectId = subjectId,
        subjectName = subjectName,
        examDateEpochDay = examDateEpochDay,
        windowStartEpochMs = windowStartEpochMs,
        windowEndEpochMs = windowEndEpochMs,
        durationMinutes = durationMinutes,
        maxMarks = maxMarks,
        passingMarks = passingMarks,
        instructions = instructions,
        questionsJson = json.encodeToString(ListSerializer(AssessmentQuestion.serializer()), questions),
        lifecycleState = lifecycle.name,
        statusReason = statusReason,
        allowRetakeUidsJson = json.encodeToString(ListSerializer(String.serializer()), allowRetakeForUids),
        createdByAdminUid = createdByAdminUid,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        synced = synced
    )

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

    private fun AssessmentSubmission.toEntity(): AssessmentSubmissionEntity = AssessmentSubmissionEntity(
        id = id,
        assessmentKind = assessmentKind.name,
        assessmentId = assessmentId,
        assessmentTitle = assessmentTitle,
        subjectName = subjectName,
        scheduledDateEpochDay = scheduledDateEpochDay,
        studentUid = studentUid,
        studentName = studentName,
        attemptNumber = attemptNumber,
        status = status.name,
        startedAtEpochMs = startedAtEpochMs,
        submittedAtEpochMs = submittedAtEpochMs,
        receiptCode = receiptCode,
        answersJson = json.encodeToString(ListSerializer(StudentQuestionAnswer.serializer()), answers),
        uploadedSheetsJson = json.encodeToString(ListSerializer(UploadedSheetPage.serializer()), uploadedSheets),
        aiEvaluationJson = aiEvaluation?.let { json.encodeToString(AssessmentAiEvaluationReport.serializer(), it) },
        adminReviewJson = adminReview?.let { json.encodeToString(AdminEvaluationReview.serializer(), it) },
        maxMarks = maxMarks,
        aiProvisionalMarks = aiProvisionalMarks,
        finalApprovedMarks = finalApprovedMarks,
        isPublishedToStudent = isPublishedToStudent,
        originalSubmissionChecksum = originalSubmissionChecksum,
        evaluationVersion = evaluationVersion,
        publishedAtEpochMs = publishedAtEpochMs,
        synced = synced
    )

    private fun AcademicAuditLogEntity.toDomain(): AcademicAuditLogItem = AcademicAuditLogItem(
        id = id,
        entityType = entityType,
        entityId = entityId,
        action = action,
        actorUid = actorUid,
        actorRole = actorRole,
        previousValue = previousValue,
        newValue = newValue,
        reason = reason,
        timestampEpochMs = timestampEpochMs,
        synced = synced
    )

    private fun decodeStringList(raw: String): List<String> =
        runCatching { json.decodeFromString(ListSerializer(String.serializer()), raw) }.getOrDefault(emptyList())

    private fun AssessmentQuestion.toMap(): Map<String, Any> = mapOf(
        "json" to json.encodeToString(AssessmentQuestion.serializer(), this)
    )

    private fun UploadedSheetPage.toMap(): Map<String, Any> = mapOf(
        "pageOrder" to pageOrder,
        "fileName" to fileName,
        "mimeType" to mimeType,
        "localUri" to localUri,
        "storagePath" to storagePath,
        "downloadUrl" to downloadUrl,
        "sha256Checksum" to sha256Checksum,
        "uploadedAtEpochMs" to uploadedAtEpochMs
    )

    private fun parseScheduleTopicFromDoc(id: String, data: Map<String, Any>?): DailyScheduleTopic? {
        if (data == null) return null
        return runCatching {
            DailyScheduleTopic(
                id = id,
                scheduledDateEpochDay = (data["scheduledDateEpochDay"] as? Number)?.toLong() ?: return null,
                subjectId = data["subjectId"] as? String ?: "general",
                subjectName = data["subjectName"] as? String ?: return null,
                chapterTitle = data["chapterTitle"] as? String ?: "",
                topicTitle = data["topicTitle"] as? String ?: return null,
                subtopics = (data["subtopics"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                expectedMinutes = (data["expectedMinutes"] as? Number)?.toInt() ?: 45,
                isMandatory = data["isMandatory"] as? Boolean ?: true,
                status = ScheduleTopicStatus.fromRaw(data["status"] as? String),
                completedAtEpochMs = (data["completedAtEpochMs"] as? Number)?.toLong(),
                completedByUid = data["completedByUid"] as? String,
                lastModifiedAtEpochMs = (data["lastModifiedAtEpochMs"] as? Number)?.toLong() ?: 0L,
                lastModifiedByUid = data["lastModifiedByUid"] as? String ?: "",
                lastModificationReason = data["lastModificationReason"] as? String ?: "",
                reminderEnabled = data["reminderEnabled"] as? Boolean ?: false,
                reminderHour = (data["reminderHour"] as? Number)?.toInt() ?: 19,
                reminderMinute = (data["reminderMinute"] as? Number)?.toInt() ?: 0,
                orderIndex = (data["orderIndex"] as? Number)?.toInt() ?: 0,
                assignedStudentUid = data["assignedStudentUid"] as? String ?: "ALL",
                createdByAdminUid = data["createdByAdminUid"] as? String ?: "",
                synced = true
            )
        }.getOrNull()
    }

    private fun parseDailyTestFromDoc(id: String, data: Map<String, Any>?): DailyTheoryTest? {
        if (data == null) return null
        return runCatching {
            val rawQuestions = (data["questions"] as? List<*>)?.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val rawJson = map["json"] as? String ?: return@mapNotNull null
                runCatching { json.decodeFromString(AssessmentQuestion.serializer(), rawJson) }.getOrNull()
            } ?: emptyList()
            DailyTheoryTest(
                id = id,
                scheduledDateEpochDay = (data["scheduledDateEpochDay"] as? Number)?.toLong() ?: return null,
                title = data["title"] as? String ?: return null,
                subjectNames = (data["subjectNames"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                topicIds = (data["topicIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                topicTitles = (data["topicTitles"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                totalMarks = (data["totalMarks"] as? Number)?.toInt() ?: 25,
                passingMarks = (data["passingMarks"] as? Number)?.toInt() ?: 13,
                durationMinutes = (data["durationMinutes"] as? Number)?.toInt() ?: 45,
                questionCount = (data["questionCount"] as? Number)?.toInt() ?: rawQuestions.size,
                instructions = data["instructions"] as? String ?: "",
                questions = rawQuestions,
                configuredByAdminUid = data["configuredByAdminUid"] as? String ?: "",
                createdAtEpochMs = System.currentTimeMillis(),
                synced = true
            )
        }.getOrNull()
    }

    private fun parseFormalExamFromDoc(id: String, data: Map<String, Any>?): FormalExamination? {
        if (data == null) return null
        return runCatching {
            val rawQuestions = (data["questions"] as? List<*>)?.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val rawJson = map["json"] as? String ?: return@mapNotNull null
                runCatching { json.decodeFromString(AssessmentQuestion.serializer(), rawJson) }.getOrNull()
            } ?: emptyList()
            FormalExamination(
                id = id,
                title = data["title"] as? String ?: return null,
                subjectId = data["subjectId"] as? String ?: "general",
                subjectName = data["subjectName"] as? String ?: return null,
                examDateEpochDay = (data["examDateEpochDay"] as? Number)?.toLong() ?: 0L,
                windowStartEpochMs = (data["windowStartEpochMs"] as? Number)?.toLong() ?: 0L,
                windowEndEpochMs = (data["windowEndEpochMs"] as? Number)?.toLong() ?: 0L,
                durationMinutes = (data["durationMinutes"] as? Number)?.toInt() ?: 180,
                maxMarks = (data["maxMarks"] as? Number)?.toInt() ?: 100,
                passingMarks = (data["passingMarks"] as? Number)?.toInt() ?: 50,
                instructions = data["instructions"] as? String ?: "",
                questions = rawQuestions,
                lifecycle = FormalExamLifecycle.fromRaw(data["lifecycleState"] as? String),
                statusReason = data["statusReason"] as? String ?: "",
                allowRetakeForUids = (data["allowRetakeForUids"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                createdByAdminUid = data["createdByAdminUid"] as? String ?: "",
                createdAtEpochMs = System.currentTimeMillis(),
                updatedAtEpochMs = System.currentTimeMillis(),
                synced = true
            )
        }.getOrNull()
    }

    private fun parseSubmissionFromDoc(id: String, data: Map<String, Any>?): AssessmentSubmission? {
        if (data == null) return null
        return runCatching {
            val answers = (data["answers"] as? List<*>)?.mapNotNull { raw ->
                val map = raw as? Map<*, *> ?: return@mapNotNull null
                val pages = (map["attachedPages"] as? List<*>)?.mapNotNull { p -> parsePageMap(p as? Map<*, *>) } ?: emptyList()
                StudentQuestionAnswer(
                    questionId = map["questionId"] as? String ?: return@mapNotNull null,
                    typedAnswer = map["typedAnswer"] as? String ?: "",
                    attachedPages = pages,
                    lastSavedAtEpochMs = (map["lastSavedAtEpochMs"] as? Number)?.toLong() ?: 0L
                )
            } ?: emptyList()
            val sheets = (data["uploadedSheets"] as? List<*>)?.mapNotNull { parsePageMap(it as? Map<*, *>) } ?: emptyList()
            val aiEval = (data["aiEvaluation"] as? Map<*, *>)?.get("json")?.let { raw ->
                runCatching { json.decodeFromString(AssessmentAiEvaluationReport.serializer(), raw as String) }.getOrNull()
            }
            val adminRev = (data["adminReview"] as? Map<*, *>)?.get("json")?.let { raw ->
                runCatching { json.decodeFromString(AdminEvaluationReview.serializer(), raw as String) }.getOrNull()
            }
            AssessmentSubmission(
                id = id,
                assessmentKind = AssessmentKind.fromRaw(data["assessmentKind"] as? String),
                assessmentId = data["assessmentId"] as? String ?: return null,
                assessmentTitle = data["assessmentTitle"] as? String ?: "",
                subjectName = data["subjectName"] as? String ?: "",
                scheduledDateEpochDay = (data["scheduledDateEpochDay"] as? Number)?.toLong() ?: 0L,
                studentUid = data["studentUid"] as? String ?: return null,
                studentName = data["studentName"] as? String ?: "MBBS Student",
                attemptNumber = (data["attemptNumber"] as? Number)?.toInt() ?: 1,
                status = SubmissionWorkflowStatus.fromRaw(data["status"] as? String),
                startedAtEpochMs = (data["startedAtEpochMs"] as? Number)?.toLong() ?: 0L,
                submittedAtEpochMs = (data["submittedAtEpochMs"] as? Number)?.toLong(),
                receiptCode = data["receiptCode"] as? String ?: "",
                answers = answers,
                uploadedSheets = sheets,
                aiEvaluation = aiEval,
                adminReview = adminRev,
                maxMarks = (data["maxMarks"] as? Number)?.toInt() ?: 25,
                aiProvisionalMarks = (data["aiProvisionalMarks"] as? Number)?.toDouble(),
                finalApprovedMarks = (data["finalApprovedMarks"] as? Number)?.toDouble(),
                isPublishedToStudent = data["isPublishedToStudent"] as? Boolean ?: false,
                originalSubmissionChecksum = data["originalSubmissionChecksum"] as? String ?: "",
                evaluationVersion = (data["evaluationVersion"] as? Number)?.toInt() ?: 0,
                publishedAtEpochMs = (data["publishedAtEpochMs"] as? Number)?.toLong(),
                synced = true
            )
        }.getOrNull()
    }

    private fun parsePageMap(map: Map<*, *>?): UploadedSheetPage? {
        if (map == null) return null
        return UploadedSheetPage(
            pageOrder = (map["pageOrder"] as? Number)?.toInt() ?: 1,
            fileName = map["fileName"] as? String ?: "sheet.jpg",
            mimeType = map["mimeType"] as? String ?: "image/jpeg",
            localUri = map["localUri"] as? String ?: "",
            storagePath = map["storagePath"] as? String ?: "",
            downloadUrl = map["downloadUrl"] as? String ?: "",
            sha256Checksum = map["sha256Checksum"] as? String ?: "",
            uploadedAtEpochMs = (map["uploadedAtEpochMs"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun parseAuditLogFromDoc(id: String, data: Map<String, Any>?): AcademicAuditLogEntity? {
        if (data == null) return null
        return AcademicAuditLogEntity(
            id = id,
            entityType = data["entityType"] as? String ?: return null,
            entityId = data["entityId"] as? String ?: return null,
            action = data["action"] as? String ?: return null,
            actorUid = data["actorUid"] as? String ?: "",
            actorRole = data["actorRole"] as? String ?: "ADMIN",
            previousValue = data["previousValue"] as? String ?: "",
            newValue = data["newValue"] as? String ?: "",
            reason = data["reason"] as? String ?: "",
            timestampEpochMs = (data["timestampEpochMs"] as? Number)?.toLong() ?: 0L,
            synced = true
        )
    }

    private fun defaultDailyTestInstructions(durationMinutes: Int, totalMarks: Int): String =
        "1. This Daily Theory Assessment is strictly scoped to today's completed MBBS schedule topics.\n" +
            "2. Total Marks: $totalMarks | Duration: $durationMinutes minutes.\n" +
            "3. You may type structured answers directly or upload clear photographs / PDF of handwritten answer sheets in page order.\n" +
            "4. Answers auto-save while in progress. Once submitted, editing is locked.\n" +
            "5. Provisional AI rubric evaluation is reviewed and approved by the Administrator before official result publication."

    private fun defaultFormalExamInstructions(
        subjectName: String,
        durationMinutes: Int,
        maxMarks: Int,
        passingMarks: Int
    ): String =
        "OFFICIAL MBBS FORMAL EXAMINATION — $subjectName\n" +
            "1. Maximum Marks: $maxMarks | Passing Marks: $passingMarks | Duration: $durationMinutes minutes.\n" +
            "2. Answer all questions systematically with clear headings, standard medical terminology, and labelled diagrams where relevant.\n" +
            "3. For handwritten sheets, write question numbers clearly at the top of each answer and upload clear, well-lit pages in strict order.\n" +
            "4. Only one final submission is permitted unless an official retake is authorized by the Administrator.\n" +
            "5. Final marks are official only after Administrator review and publication."

    private companion object {
        const val TAG = "AcademicMgmtRepo"
    }
}
