package com.example.data.offline

import com.example.data.local.FlashcardEntity
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsLearningDao
import com.example.data.local.OfflineDownloadPackEntity
import com.example.data.local.SmartExamNoteEntity
import com.example.data.notes.InbuiltSmartNoteProvider
import com.example.domain.model.AnswerStatus
import com.example.domain.model.ComparisonTable
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID

class OfflinePackRepository(
    private val dao: MedAsDao,
    private val learningDao: MedAsLearningDao,
    private val inbuiltProvider: InbuiltSmartNoteProvider
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeDownloadedPacks(): Flow<List<OfflineDownloadPackEntity>> =
        learningDao.observeOfflineDownloadPacks()

    suspend fun downloadSubjectNotesPack(
        subjectId: String,
        marksOption: ExamMarksOption = ExamMarksOption.FIVE
    ): Result<OfflineDownloadPackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val subject = dao.getSubjectByIdSync(subjectId)
                ?: error("Subject not found for offline caching.")
            val chaptersById = dao.getAllChaptersSync()
                .filter { it.subjectId == subjectId }
                .associateBy { it.id }
            val questionRows = dao.observeQuestionsBySubject(subjectId).first()
            require(questionRows.isNotEmpty()) {
                "No questions found in ${subject.name} to cache offline."
            }

            val notesToInsert = mutableListOf<SmartExamNoteEntity>()
            val flashcardsToInsert = mutableListOf<FlashcardEntity>()
            val existingCardQIds = dao.getAllFlashcardsSync()
                .mapNotNull { it.questionId }
                .toHashSet()
            var estimatedBytes = 0L

            questionRows.forEach { row ->
                val qDomain = QuestionItem(
                    id = row.id,
                    subjectId = row.subjectId,
                    chapterId = row.chapterId,
                    topicId = row.topicId,
                    importBatchId = row.importBatchId,
                    sourceType = runCatching { QuestionSourceType.valueOf(row.sourceType) }
                        .getOrDefault(QuestionSourceType.TM_ORIGINAL),
                    originalText = row.originalText,
                    questionType = runCatching { QuestionFormatType.valueOf(row.questionType) }
                        .getOrDefault(QuestionFormatType.SAQ_VSAQ),
                    starCount = row.starCount,
                    originalStarMark = row.originalStarMark,
                    importanceLabel = row.importanceLabel,
                    marksHint = row.marksHint,
                    remarks = row.remarks,
                    categoryTags = row.categoryTags.split('|').filter { it.isNotBlank() },
                    sourcePage = row.sourcePage,
                    orderIndex = row.orderIndex,
                    answerStatus = runCatching { AnswerStatus.valueOf(row.answerStatus) }
                        .getOrDefault(AnswerStatus.PENDING),
                    isBookmarked = row.isBookmarked,
                    linkedCount = row.linkedCount,
                    isAsramFirstInternal = row.isAsramFirstInternal,
                    hasCachedNote = row.hasCachedNote
                )
                val chapterTitle = chaptersById[row.chapterId]?.title ?: subject.name
                val resolved = inbuiltProvider.buildInbuiltNote(
                    question = qDomain,
                    subjectName = subject.name,
                    chapterTitle = chapterTitle,
                    marksOption = marksOption
                )
                val sectionsJson = json.encodeToString(ListSerializer(ExamNoteSection.serializer()), resolved.sections)
                val tablesJson = json.encodeToString(ListSerializer(ComparisonTable.serializer()), resolved.comparisonTables)
                val flowchartJson = resolved.flowchart?.let { json.encodeToString(FlowchartBlock.serializer(), it) }
                val diagramsJson = json.encodeToString(ListSerializer(MedicalDiagramSpec.serializer()), resolved.diagrams)
                val pearlsJson = json.encodeToString(ListSerializer(String.serializer()), resolved.vivaPearls)

                estimatedBytes += (
                    resolved.level1Understand.length +
                        resolved.level2Learn.length +
                        sectionsJson.length +
                        tablesJson.length +
                        diagramsJson.length
                    ).toLong()

                notesToInsert.add(
                    SmartExamNoteEntity(
                        id = "${row.id}_${marksOption.marks}m",
                        questionId = row.id,
                        marks = marksOption.marks,
                        level1Understand = resolved.level1Understand,
                        level2Learn = resolved.level2Learn,
                        sectionsJson = sectionsJson,
                        comparisonTablesJson = tablesJson,
                        flowchartJson = flowchartJson,
                        diagramsJson = diagramsJson,
                        vivaPearlsJson = pearlsJson,
                        isVerified = resolved.isVerified,
                        generatedAtEpochMs = System.currentTimeMillis(),
                        originalQuestion = row.originalText,
                        subjectName = subject.name,
                        chapterTitle = chapterTitle,
                        diagramRefsJson = json.encodeToString(
                            ListSerializer(String.serializer()),
                            resolved.diagrams.map { it.id }
                        ),
                        contentVersion = 1,
                        generationStatus = NoteGenerationStatus.READY_COMPLETE.name,
                        lastError = null,
                        verifiedBackupJson = null,
                        subjectId = row.subjectId,
                        syllabusVersion = resolved.syllabusVersion,
                        questionFingerprint = resolved.questionFingerprint,
                        relevanceStatus = resolved.relevanceStatus.name,
                        validationNote = resolved.validationNote
                    )
                )

                // Also pre-seed high-yield flashcards if absent
                if (row.starCount >= 5 && row.id !in existingCardQIds) {
                    val now = System.currentTimeMillis()
                    flashcardsToInsert.add(
                        FlashcardEntity(
                            id = UUID.randomUUID().toString(),
                            questionId = row.id,
                            subjectId = subject.id,
                            subjectName = subject.name,
                            chapterTitle = chapterTitle,
                            frontPrompt = row.originalText,
                            backAnswer = resolved.level1Understand,
                            diagramJson = resolved.diagrams.firstOrNull()?.let {
                                json.encodeToString(MedicalDiagramSpec.serializer(), it)
                            },
                            isDifficult = false,
                            repetitions = 0,
                            intervalDays = 0,
                            easeFactor = 2.5f,
                            nextReviewAtEpochMs = now,
                            lastReviewedAtEpochMs = null,
                            createdAtEpochMs = now
                        )
                    )
                    existingCardQIds.add(row.id)
                }
            }

            if (notesToInsert.isNotEmpty()) {
                dao.insertSmartNotesIgnore(notesToInsert)
            }
            if (flashcardsToInsert.isNotEmpty()) {
                dao.insertFlashcardsIgnore(flashcardsToInsert)
            }

            val pack = OfflineDownloadPackEntity(
                packId = "notes_${subjectId}_${marksOption.marks}m",
                packType = "SUBJECT_NOTES",
                subjectId = subjectId,
                title = "${subject.name} (${marksOption.label} Notes + Flashcards)",
                itemCount = notesToInsert.size,
                cachedBytesEstimate = estimatedBytes.coerceAtLeast(1024L),
                downloadedAtEpochMs = System.currentTimeMillis(),
                isDownloaded = true
            )
            learningDao.upsertOfflineDownloadPack(pack)
            pack
        }
    }

    suspend fun downloadCustomModulePack(
        packId: String,
        packType: String,
        subjectId: String,
        title: String,
        itemCount: Int,
        bytesEstimate: Long
    ): OfflineDownloadPackEntity {
        val pack = OfflineDownloadPackEntity(
            packId = packId,
            packType = packType,
            subjectId = subjectId,
            title = title,
            itemCount = itemCount,
            cachedBytesEstimate = bytesEstimate,
            downloadedAtEpochMs = System.currentTimeMillis(),
            isDownloaded = true
        )
        learningDao.upsertOfflineDownloadPack(pack)
        return pack
    }

    suspend fun removeDownloadPackRecord(packId: String) {
        learningDao.deleteOfflineDownloadPack(packId)
    }
}
