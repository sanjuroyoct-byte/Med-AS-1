package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.local.ChapterEntity
import com.example.data.local.FlashcardEntity
import com.example.data.local.MedAsDao
import com.example.data.local.PracticalVivaStationEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.RevisionBookEntryEntity
import com.example.data.local.SmartExamNoteEntity
import com.example.data.local.StudyPlanTaskEntity
import com.example.data.local.TimedExamAttemptEntity
import com.example.data.local.TopicEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupChapterDto(
    val id: String,
    val subjectId: String,
    val title: String,
    val orderIndex: Int,
    val isCustom: Boolean
)

@Serializable
data class BackupTopicDto(
    val id: String,
    val chapterId: String,
    val title: String,
    val orderIndex: Int,
    val isHighYieldFocus: Boolean = false
)

@Serializable
data class BackupQuestionDto(
    val id: String,
    val subjectId: String,
    val chapterId: String,
    val topicId: String? = null,
    val importBatchId: String? = null,
    val sourceType: String,
    val originalText: String,
    val normalizedKey: String,
    val questionType: String,
    val starCount: Int,
    val originalStarMark: String,
    val importanceLabel: String,
    val marksHint: String? = null,
    val remarks: String? = null,
    val categoryTags: String,
    val sourcePage: Int,
    val orderIndex: Int,
    val answerStatus: String,
    val isBookmarked: Boolean = false,
    val isAsramFirstInternal: Boolean = false
)

@Serializable
data class BackupQuestionStateDto(
    val questionId: String,
    val answerStatus: String,
    val isBookmarked: Boolean,
    val isAsramFirstInternal: Boolean
)

@Serializable
data class BackupSmartNoteDto(
    val id: String,
    val questionId: String,
    val marks: Int,
    val level1Understand: String,
    val level2Learn: String,
    val sectionsJson: String,
    val comparisonTablesJson: String,
    val flowchartJson: String? = null,
    val diagramsJson: String,
    val vivaPearlsJson: String,
    val isVerified: Boolean = false,
    val generatedAtEpochMs: Long,
    val originalQuestion: String = "",
    val subjectName: String = "",
    val chapterTitle: String = "",
    val diagramRefsJson: String = "[]",
    val contentVersion: Int = 1,
    val generationStatus: String = "READY_COMPLETE",
    val lastError: String? = null,
    val verifiedBackupJson: String? = null
)

@Serializable
data class BackupStudyPlanTaskDto(
    val id: String,
    val title: String,
    val subjectId: String? = null,
    val subjectName: String = "",
    val questionId: String? = null,
    val planPeriod: String = "DAILY",
    val scheduledDateEpochDay: Long,
    val targetMinutes: Int = 30,
    val isCompleted: Boolean = false,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val notes: String = "",
    val createdAtEpochMs: Long,
    val completedAtEpochMs: Long? = null
)

@Serializable
data class BackupFlashcardDto(
    val id: String,
    val questionId: String? = null,
    val subjectId: String? = null,
    val subjectName: String = "",
    val chapterTitle: String = "",
    val frontPrompt: String,
    val backAnswer: String,
    val diagramJson: String? = null,
    val isDifficult: Boolean = false,
    val repetitions: Int = 0,
    val intervalDays: Int = 0,
    val easeFactor: Float = 2.5f,
    val nextReviewAtEpochMs: Long,
    val lastReviewedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long
)

@Serializable
data class BackupRevisionBookEntryDto(
    val id: String,
    val questionId: String,
    val subjectId: String,
    val subjectName: String,
    val chapterTitle: String,
    val originalQuestion: String,
    val marks: Int = 5,
    val personalNotes: String = "",
    val savedAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
data class BackupVivaStationDto(
    val id: String,
    val subjectId: String,
    val subjectName: String,
    val category: String,
    val title: String,
    val scenarioSummary: String,
    val identificationCluesJson: String,
    val questionsJson: String,
    val diagramJson: String? = null,
    val isMastered: Boolean = false,
    val isCustomOrAi: Boolean = false,
    val createdAtEpochMs: Long
)

@Serializable
data class BackupTimedExamAttemptDto(
    val id: String,
    val title: String,
    val subjectId: String? = null,
    val subjectName: String,
    val totalMarks: Int,
    val durationMinutes: Int,
    val scoredMarks: Int,
    val completedAtEpochMs: Long,
    val itemsJson: String
)

@Serializable
data class MedAsBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long,
    val customChapters: List<BackupChapterDto> = emptyList(),
    val customTopics: List<BackupTopicDto> = emptyList(),
    val additionalQuestions: List<BackupQuestionDto> = emptyList(),
    val questionStates: List<BackupQuestionStateDto> = emptyList(),
    val smartNotes: List<BackupSmartNoteDto> = emptyList(),
    val studyPlanTasks: List<BackupStudyPlanTaskDto> = emptyList(),
    val flashcards: List<BackupFlashcardDto> = emptyList(),
    val revisionBookEntries: List<BackupRevisionBookEntryDto> = emptyList(),
    val vivaStations: List<BackupVivaStationDto> = emptyList(),
    val timedExamAttempts: List<BackupTimedExamAttemptDto> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

data class BackupRestoreSummary(
    val restoredNotesCount: Int,
    val restoredTasksCount: Int,
    val restoredFlashcardsCount: Int,
    val restoredRevisionEntriesCount: Int,
    val restoredVivaStationsCount: Int = 0,
    val restoredMockAttemptsCount: Int = 0
)

object OfflineBackupManager {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = false
        encodeDefaults = true
    }

    fun serializePayload(payload: MedAsBackupPayload): String =
        json.encodeToString(MedAsBackupPayload.serializer(), payload)

    fun parsePayload(rawJson: String): Result<MedAsBackupPayload> = runCatching {
        require(rawJson.isNotBlank()) { "Backup file is empty." }
        val parsed = json.decodeFromString(MedAsBackupPayload.serializer(), rawJson)
        require(parsed.schemaVersion >= 1) { "Unsupported MED SIGN backup version." }
        parsed
    }

    suspend fun exportBackupToUri(
        context: Context,
        dao: MedAsDao,
        uri: Uri
    ): Result<MedAsBackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = collectPayloadFromDao(dao)
            val serialized = serializePayload(payload)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(serialized.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: throw IllegalStateException("Unable to write to the selected backup file.")
            payload
        }
    }

    suspend fun restoreBackupFromUri(
        context: Context,
        dao: MedAsDao,
        uri: Uri
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > 20 * 1024 * 1024) {
                    throw IllegalArgumentException("Backup file exceeds 20 MB limit.")
                }
                bytes.toString(Charsets.UTF_8)
            } ?: throw IllegalStateException("Unable to read the selected backup file.")
            val payload = parsePayload(rawJson).getOrThrow()
            applyPayloadNonDestructively(dao, payload)
        }
    }

    suspend fun collectPayloadFromDao(dao: MedAsDao): MedAsBackupPayload {
        val chapters = dao.getAllChaptersSync().filter { it.isCustom }.map {
            BackupChapterDto(it.id, it.subjectId, it.title, it.orderIndex, it.isCustom)
        }
        val topics = dao.getAllTopicsSync().map {
            BackupTopicDto(it.id, it.chapterId, it.title, it.orderIndex, it.isHighYieldFocus)
        }
        val allQuestions = dao.getAllQuestionsSync()
        val additionalQuestions = allQuestions.filter { it.sourceType == "ADDITIONAL_SYLLABUS" }.map {
            BackupQuestionDto(
                id = it.id,
                subjectId = it.subjectId,
                chapterId = it.chapterId,
                topicId = it.topicId,
                importBatchId = it.importBatchId,
                sourceType = it.sourceType,
                originalText = it.originalText,
                normalizedKey = it.normalizedKey,
                questionType = it.questionType,
                starCount = it.starCount,
                originalStarMark = it.originalStarMark,
                importanceLabel = it.importanceLabel,
                marksHint = it.marksHint,
                remarks = it.remarks,
                categoryTags = it.categoryTags,
                sourcePage = it.sourcePage,
                orderIndex = it.orderIndex,
                answerStatus = it.answerStatus,
                isBookmarked = it.isBookmarked,
                isAsramFirstInternal = it.isAsramFirstInternal
            )
        }
        val questionStates = allQuestions.map {
            BackupQuestionStateDto(
                questionId = it.id,
                answerStatus = it.answerStatus,
                isBookmarked = it.isBookmarked,
                isAsramFirstInternal = it.isAsramFirstInternal
            )
        }
        val smartNotes = dao.getAllSmartNotesSync().map {
            BackupSmartNoteDto(
                id = it.id,
                questionId = it.questionId,
                marks = it.marks,
                level1Understand = it.level1Understand,
                level2Learn = it.level2Learn,
                sectionsJson = it.sectionsJson,
                comparisonTablesJson = it.comparisonTablesJson,
                flowchartJson = it.flowchartJson,
                diagramsJson = it.diagramsJson,
                vivaPearlsJson = it.vivaPearlsJson,
                isVerified = it.isVerified,
                generatedAtEpochMs = it.generatedAtEpochMs,
                originalQuestion = it.originalQuestion,
                subjectName = it.subjectName,
                chapterTitle = it.chapterTitle,
                diagramRefsJson = it.diagramRefsJson,
                contentVersion = it.contentVersion,
                generationStatus = it.generationStatus,
                lastError = it.lastError,
                verifiedBackupJson = it.verifiedBackupJson
            )
        }
        val studyPlanTasks = dao.getAllStudyPlanTasksSync().map {
            BackupStudyPlanTaskDto(
                id = it.id,
                title = it.title,
                subjectId = it.subjectId,
                subjectName = it.subjectName,
                questionId = it.questionId,
                planPeriod = it.planPeriod,
                scheduledDateEpochDay = it.scheduledDateEpochDay,
                targetMinutes = it.targetMinutes,
                isCompleted = it.isCompleted,
                reminderEnabled = it.reminderEnabled,
                reminderHour = it.reminderHour,
                reminderMinute = it.reminderMinute,
                notes = it.notes,
                createdAtEpochMs = it.createdAtEpochMs,
                completedAtEpochMs = it.completedAtEpochMs
            )
        }
        val flashcards = dao.getAllFlashcardsSync().map {
            BackupFlashcardDto(
                id = it.id,
                questionId = it.questionId,
                subjectId = it.subjectId,
                subjectName = it.subjectName,
                chapterTitle = it.chapterTitle,
                frontPrompt = it.frontPrompt,
                backAnswer = it.backAnswer,
                diagramJson = it.diagramJson,
                isDifficult = it.isDifficult,
                repetitions = it.repetitions,
                intervalDays = it.intervalDays,
                easeFactor = it.easeFactor,
                nextReviewAtEpochMs = it.nextReviewAtEpochMs,
                lastReviewedAtEpochMs = it.lastReviewedAtEpochMs,
                createdAtEpochMs = it.createdAtEpochMs
            )
        }
        val revisionBookEntries = dao.getAllRevisionBookEntriesSync().map {
            BackupRevisionBookEntryDto(
                id = it.id,
                questionId = it.questionId,
                subjectId = it.subjectId,
                subjectName = it.subjectName,
                chapterTitle = it.chapterTitle,
                originalQuestion = it.originalQuestion,
                marks = it.marks,
                personalNotes = it.personalNotes,
                savedAtEpochMs = it.savedAtEpochMs,
                updatedAtEpochMs = it.updatedAtEpochMs
            )
        }

        val vivaStations = dao.getAllPracticalVivaStationsSync().map {
            BackupVivaStationDto(
                id = it.id,
                subjectId = it.subjectId,
                subjectName = it.subjectName,
                category = it.category,
                title = it.title,
                scenarioSummary = it.scenarioSummary,
                identificationCluesJson = it.identificationCluesJson,
                questionsJson = it.questionsJson,
                diagramJson = it.diagramJson,
                isMastered = it.isMastered,
                isCustomOrAi = it.isCustomOrAi,
                createdAtEpochMs = it.createdAtEpochMs
            )
        }
        val timedExamAttempts = dao.getAllTimedExamAttemptsSync().map {
            BackupTimedExamAttemptDto(
                id = it.id,
                title = it.title,
                subjectId = it.subjectId,
                subjectName = it.subjectName,
                totalMarks = it.totalMarks,
                durationMinutes = it.durationMinutes,
                scoredMarks = it.scoredMarks,
                completedAtEpochMs = it.completedAtEpochMs,
                itemsJson = it.itemsJson
            )
        }

        return MedAsBackupPayload(
            exportedAtEpochMs = System.currentTimeMillis(),
            customChapters = chapters,
            customTopics = topics,
            additionalQuestions = additionalQuestions,
            questionStates = questionStates,
            smartNotes = smartNotes,
            studyPlanTasks = studyPlanTasks,
            flashcards = flashcards,
            revisionBookEntries = revisionBookEntries,
            vivaStations = vivaStations,
            timedExamAttempts = timedExamAttempts
        )
    }

    suspend fun applyPayloadNonDestructively(
        dao: MedAsDao,
        payload: MedAsBackupPayload
    ): BackupRestoreSummary {
        // 1. Insert custom chapters, topics, additional questions without overwriting existing data
        if (payload.customChapters.isNotEmpty()) {
            dao.insertChaptersIgnore(
                payload.customChapters.map {
                    ChapterEntity(it.id, it.subjectId, it.title, it.orderIndex, it.isCustom)
                }
            )
        }
        payload.customTopics.forEach { topic ->
            runCatching {
                dao.insertTopic(
                    TopicEntity(topic.id, topic.chapterId, topic.title, topic.orderIndex, topic.isHighYieldFocus)
                )
            }
        }
        if (payload.additionalQuestions.isNotEmpty()) {
            dao.insertQuestionsIgnore(
                payload.additionalQuestions.map {
                    QuestionEntity(
                        id = it.id,
                        subjectId = it.subjectId,
                        chapterId = it.chapterId,
                        topicId = it.topicId,
                        importBatchId = it.importBatchId,
                        sourceType = it.sourceType,
                        originalText = it.originalText,
                        normalizedKey = it.normalizedKey,
                        questionType = it.questionType,
                        starCount = it.starCount,
                        originalStarMark = it.originalStarMark,
                        importanceLabel = it.importanceLabel,
                        marksHint = it.marksHint,
                        remarks = it.remarks,
                        categoryTags = it.categoryTags,
                        sourcePage = it.sourcePage,
                        orderIndex = it.orderIndex,
                        answerStatus = it.answerStatus,
                        isBookmarked = it.isBookmarked,
                        isAsramFirstInternal = it.isAsramFirstInternal
                    )
                }
            )
        }

        // 2. Restore bookmarks, ASRAM tags & completion status cleanly (only upgrade or merge bookmarks/ASRAM)
        val existingQuestions = dao.getAllQuestionsSync().associateBy { it.id }
        payload.questionStates.forEach { state ->
            val current = existingQuestions[state.questionId] ?: return@forEach
            if (state.isBookmarked && !current.isBookmarked) {
                dao.updateQuestionBookmark(state.questionId, true)
            }
            if (state.isAsramFirstInternal && !current.isAsramFirstInternal) {
                dao.updateQuestionAsramTag(state.questionId, true)
            }
            if (current.answerStatus == "PENDING" && state.answerStatus != "PENDING") {
                dao.updateQuestionAnswerStatus(state.questionId, state.answerStatus)
            }
        }

        // 3. Merge Smart Exam Notes non-destructively (insert missing, upgrade only if incoming is newer/ready & local isn't verified)
        var notesCount = 0
        payload.smartNotes.forEach { dto ->
            if (!existingQuestions.containsKey(dto.questionId) &&
                payload.additionalQuestions.none { it.id == dto.questionId }
            ) {
                return@forEach
            }
            val existing = dao.getSmartNoteSync(dto.questionId, dto.marks)
            val entity = SmartExamNoteEntity(
                id = dto.id,
                questionId = dto.questionId,
                marks = dto.marks,
                level1Understand = dto.level1Understand,
                level2Learn = dto.level2Learn,
                sectionsJson = dto.sectionsJson,
                comparisonTablesJson = dto.comparisonTablesJson,
                flowchartJson = dto.flowchartJson,
                diagramsJson = dto.diagramsJson,
                vivaPearlsJson = dto.vivaPearlsJson,
                isVerified = dto.isVerified,
                generatedAtEpochMs = dto.generatedAtEpochMs,
                originalQuestion = dto.originalQuestion,
                subjectName = dto.subjectName,
                chapterTitle = dto.chapterTitle,
                diagramRefsJson = dto.diagramRefsJson,
                contentVersion = dto.contentVersion,
                generationStatus = dto.generationStatus,
                lastError = dto.lastError,
                verifiedBackupJson = dto.verifiedBackupJson
            )
            if (existing == null) {
                dao.upsertSmartNote(entity)
                notesCount += 1
            } else if (!existing.isVerified && dto.isVerified) {
                dao.upsertSmartNote(entity)
                notesCount += 1
            } else if (dto.generationStatus == "READY_COMPLETE" &&
                existing.generationStatus != "READY_COMPLETE"
            ) {
                dao.upsertSmartNote(entity)
                notesCount += 1
            }
        }

        // 4. Insert missing Study Plan tasks, Flashcards, and Revision Book entries
        if (payload.studyPlanTasks.isNotEmpty()) {
            dao.insertStudyPlanTasksIgnore(
                payload.studyPlanTasks.map {
                    StudyPlanTaskEntity(
                        id = it.id,
                        title = it.title,
                        subjectId = it.subjectId,
                        subjectName = it.subjectName,
                        questionId = it.questionId,
                        planPeriod = it.planPeriod,
                        scheduledDateEpochDay = it.scheduledDateEpochDay,
                        targetMinutes = it.targetMinutes,
                        isCompleted = it.isCompleted,
                        reminderEnabled = it.reminderEnabled,
                        reminderHour = it.reminderHour,
                        reminderMinute = it.reminderMinute,
                        notes = it.notes,
                        createdAtEpochMs = it.createdAtEpochMs,
                        completedAtEpochMs = it.completedAtEpochMs
                    )
                }
            )
        }

        if (payload.flashcards.isNotEmpty()) {
            dao.insertFlashcardsIgnore(
                payload.flashcards.map {
                    FlashcardEntity(
                        id = it.id,
                        questionId = it.questionId,
                        subjectId = it.subjectId,
                        subjectName = it.subjectName,
                        chapterTitle = it.chapterTitle,
                        frontPrompt = it.frontPrompt,
                        backAnswer = it.backAnswer,
                        diagramJson = it.diagramJson,
                        isDifficult = it.isDifficult,
                        repetitions = it.repetitions,
                        intervalDays = it.intervalDays,
                        easeFactor = it.easeFactor,
                        nextReviewAtEpochMs = it.nextReviewAtEpochMs,
                        lastReviewedAtEpochMs = it.lastReviewedAtEpochMs,
                        createdAtEpochMs = it.createdAtEpochMs
                    )
                }
            )
        }

        val validRevisionEntries = payload.revisionBookEntries.filter { dto ->
            existingQuestions.containsKey(dto.questionId) ||
                payload.additionalQuestions.any { it.id == dto.questionId }
        }
        if (validRevisionEntries.isNotEmpty()) {
            dao.insertRevisionBookEntriesIgnore(
                validRevisionEntries.map {
                    RevisionBookEntryEntity(
                        id = it.id,
                        questionId = it.questionId,
                        subjectId = it.subjectId,
                        subjectName = it.subjectName,
                        chapterTitle = it.chapterTitle,
                        originalQuestion = it.originalQuestion,
                        marks = it.marks,
                        personalNotes = it.personalNotes,
                        savedAtEpochMs = it.savedAtEpochMs,
                        updatedAtEpochMs = it.updatedAtEpochMs
                    )
                }
            )
        }

        // 5. Merge Stage 5 Practical Viva stations & Timed Mock Exam attempts non-destructively
        var vivaRestored = 0
        if (payload.vivaStations.isNotEmpty()) {
            val existingViva = dao.getAllPracticalVivaStationsSync().associateBy { it.id }
            val missingStations = payload.vivaStations.filter { it.id !in existingViva }.map {
                PracticalVivaStationEntity(
                    id = it.id,
                    subjectId = it.subjectId,
                    subjectName = it.subjectName,
                    category = it.category,
                    title = it.title,
                    scenarioSummary = it.scenarioSummary,
                    identificationCluesJson = it.identificationCluesJson,
                    questionsJson = it.questionsJson,
                    diagramJson = it.diagramJson,
                    isMastered = it.isMastered,
                    isCustomOrAi = it.isCustomOrAi,
                    createdAtEpochMs = it.createdAtEpochMs
                )
            }
            if (missingStations.isNotEmpty()) {
                dao.insertPracticalVivaStationsIgnore(missingStations)
                vivaRestored += missingStations.size
            }
            payload.vivaStations.forEach { dto ->
                val current = existingViva[dto.id]
                if (current != null && dto.isMastered && !current.isMastered) {
                    dao.updatePracticalVivaMastered(dto.id, true)
                    vivaRestored += 1
                }
            }
        }

        if (payload.timedExamAttempts.isNotEmpty()) {
            dao.insertTimedExamAttemptsIgnore(
                payload.timedExamAttempts.map {
                    TimedExamAttemptEntity(
                        id = it.id,
                        title = it.title,
                        subjectId = it.subjectId,
                        subjectName = it.subjectName,
                        totalMarks = it.totalMarks,
                        durationMinutes = it.durationMinutes,
                        scoredMarks = it.scoredMarks,
                        completedAtEpochMs = it.completedAtEpochMs,
                        itemsJson = it.itemsJson
                    )
                }
            )
        }

        return BackupRestoreSummary(
            restoredNotesCount = notesCount,
            restoredTasksCount = payload.studyPlanTasks.size,
            restoredFlashcardsCount = payload.flashcards.size,
            restoredRevisionEntriesCount = validRevisionEntries.size,
            restoredVivaStationsCount = vivaRestored,
            restoredMockAttemptsCount = payload.timedExamAttempts.size
        )
    }
}
