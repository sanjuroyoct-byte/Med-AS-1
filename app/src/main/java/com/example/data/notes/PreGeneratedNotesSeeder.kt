package com.example.data.notes

import android.content.Context
import com.example.data.ai.GeneratedDiagramDto
import com.example.data.local.MedAsDao
import com.example.data.local.NotePrepQueueEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.SmartExamNoteEntity
import com.example.domain.model.AnswerStatus
import com.example.domain.model.ComparisonTable
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.PrepPriorityTier
import com.example.domain.model.PrepQueueStatus
import com.example.domain.model.QuestionSourceType
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Serializable
data class InstantNotesSeedBundleDto(
    val contentVersion: Int = 1,
    val notes: List<SeededSmartNoteDto> = emptyList()
)

@Serializable
data class SeededSmartNoteDto(
    val questionId: String,
    val marks: Int,
    val subjectName: String,
    val chapterTitle: String,
    val originalQuestion: String,
    val generationStatus: String = NoteGenerationStatus.READY_COMPLETE.name,
    val isVerified: Boolean = true,
    val level1Understand: String,
    val level2Learn: String,
    val examSections: List<ExamNoteSection> = emptyList(),
    val comparisonTables: List<ComparisonTable> = emptyList(),
    val flowchart: FlowchartBlock? = null,
    val diagrams: List<GeneratedDiagramDto> = emptyList(),
    val vivaPearls: List<String> = emptyList()
)

object NotePreparationPriority {

    fun classify(question: QuestionEntity): Pair<PrepPriorityTier, Int> {
        return when {
            question.isAsramFirstInternal -> {
                PrepPriorityTier.ASRAM_FIRST_INTERNAL to (1000 + question.starCount * 20)
            }
            question.sourceType == QuestionSourceType.TM_ORIGINAL.name && question.starCount >= 5 -> {
                PrepPriorityTier.HIGH_YIELD_TM to (500 + question.starCount * 20)
            }
            question.sourceType == QuestionSourceType.TM_ORIGINAL.name -> {
                PrepPriorityTier.OTHER_TM to (200 + question.starCount * 20)
            }
            else -> {
                PrepPriorityTier.ADDITIONAL_SYLLABUS to 100
            }
        }
    }

    fun defaultMarksForQuestion(question: QuestionEntity): Int {
        val hint = question.marksHint.orEmpty().lowercase()
        return when {
            hint.contains("15") -> 15
            hint.contains("10") || question.questionType == "LAQ" -> 10
            hint.contains("3") -> 3
            hint.contains("2") || question.questionType == "VSAQ" -> 2
            else -> 5
        }
    }
}

class PreGeneratedNotesSeeder(
    private val context: Context?,
    private val dao: MedAsDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun seedPreGeneratedNotesAndQueue() {
        val assetManager = context?.assets
        val rawSeedJson = runCatching {
            assetManager?.open(SEED_ASSET_PATH)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()

        val allQuestions = dao.getAllQuestionsSync()
        val questionsById = allQuestions.associateBy { it.id }
        val now = System.currentTimeMillis()

        if (!rawSeedJson.isNullOrBlank()) {
            val bundle = parseSeedAssetJson(rawSeedJson)
            val entitiesToInsert = mutableListOf<SmartExamNoteEntity>()
            val entitiesToRefresh = mutableListOf<SmartExamNoteEntity>()

            for (dto in bundle.notes) {
                val question = questionsById[dto.questionId] ?: continue
                val existing = dao.getSmartNoteSync(dto.questionId, dto.marks)
                val isOutdatedPreGeneratedSeed = existing != null &&
                    existing.contentVersion < bundle.contentVersion &&
                    existing.validationNote.orEmpty().contains("pre-generated seed", ignoreCase = true)

                if (existing != null && !isOutdatedPreGeneratedSeed) {
                    // Preserve any user-verified, custom AI/PDF, or already up-to-date note saved locally
                    if (existing.isVerified || existing.contentVersion >= bundle.contentVersion) {
                        continue
                    }
                    // Never downgrade READY_COMPLETE with BASIC_PREPARED
                    if (existing.generationStatus == NoteGenerationStatus.READY_COMPLETE.name) {
                        continue
                    }
                }

                val noteId = "${dto.questionId}_${dto.marks}"
                val diagramSpecs = dto.diagrams.mapIndexed { idx, diag ->
                    MedicalDiagramSpec(
                        id = "${noteId}_diag_${idx + 1}",
                        title = diag.title,
                        category = diag.category,
                        caption = diag.caption,
                        diagramType = diag.diagramType,
                        nodes = diag.nodes,
                        edges = diag.edges,
                        legendItems = diag.legendItems,
                        localImagePath = null
                    )
                }
                val diagramRefs = diagramSpecs.map { it.id }
                val statusEnum = runCatching { NoteGenerationStatus.valueOf(dto.generationStatus) }
                    .getOrDefault(NoteGenerationStatus.READY_COMPLETE)

                val normalizedQ = QuestionContentValidator.normalizeText(question.originalText)
                val fingerprint = QuestionContentValidator.computeFingerprint(
                    subjectId = question.subjectId,
                    chapterId = question.chapterId,
                    normalizedQuestion = normalizedQ
                )
                val syllabusVer = question.importBatchId?.takeIf { it.isNotBlank() }
                    ?: QuestionContentValidator.DEFAULT_SYLLABUS_VERSION

                val entity = SmartExamNoteEntity(
                    id = noteId,
                    questionId = dto.questionId,
                    marks = dto.marks,
                    level1Understand = dto.level1Understand,
                    level2Learn = dto.level2Learn,
                    sectionsJson = json.encodeToString(ListSerializer(ExamNoteSection.serializer()), dto.examSections),
                    comparisonTablesJson = json.encodeToString(ListSerializer(ComparisonTable.serializer()), dto.comparisonTables),
                    flowchartJson = dto.flowchart?.let { json.encodeToString(FlowchartBlock.serializer(), it) },
                    diagramsJson = json.encodeToString(ListSerializer(MedicalDiagramSpec.serializer()), diagramSpecs),
                    vivaPearlsJson = json.encodeToString(ListSerializer(String.serializer()), dto.vivaPearls),
                    isVerified = dto.isVerified && statusEnum == NoteGenerationStatus.READY_COMPLETE,
                    generatedAtEpochMs = now,
                    originalQuestion = question.originalText,
                    subjectName = dto.subjectName,
                    chapterTitle = dto.chapterTitle,
                    diagramRefsJson = json.encodeToString(ListSerializer(String.serializer()), diagramRefs),
                    contentVersion = bundle.contentVersion,
                    generationStatus = statusEnum.name,
                    lastError = null,
                    verifiedBackupJson = null,
                    subjectId = question.subjectId,
                    syllabusVersion = syllabusVer,
                    questionFingerprint = fingerprint,
                    relevanceStatus = com.example.domain.model.NoteRelevanceStatus.VERIFIED.name,
                    validationNote = "Exact question-ID verified pre-generated seed."
                )
                if (isOutdatedPreGeneratedSeed) {
                    entitiesToRefresh.add(entity)
                } else {
                    entitiesToInsert.add(entity)
                }

                if (statusEnum == NoteGenerationStatus.READY_COMPLETE && question.answerStatus == AnswerStatus.PENDING.name) {
                    dao.updateQuestionAnswerStatus(
                        questionId = question.id,
                        status = if (dto.isVerified) AnswerStatus.COMPLETED.name else AnswerStatus.AWAITING_VERIFICATION.name
                    )
                }
            }

            if (entitiesToInsert.isNotEmpty()) {
                dao.insertSmartNotesIgnore(entitiesToInsert)
            }
            entitiesToRefresh.forEach { updatedSeed ->
                dao.upsertSmartNote(updatedSeed)
            }
        }

        // Sync initial prioritized preparation queue without duplicating existing queue entries
        if (allQuestions.isNotEmpty()) {
            dao.resetStuckInProgressQueueItems(now)
            val readyKeys = dao.getReadySmartNoteKeysSync().toHashSet()
            val queueItems = allQuestions.map { q ->
                val targetMarks = NotePreparationPriority.defaultMarksForQuestion(q)
                val (tier, score) = NotePreparationPriority.classify(q)
                val key = "${q.id}_$targetMarks"
                val initialStatus = if (key in readyKeys) {
                    PrepQueueStatus.COMPLETED.name
                } else {
                    PrepQueueStatus.QUEUED.name
                }
                NotePrepQueueEntity(
                    id = "queue_${q.id}_$targetMarks",
                    questionId = q.id,
                    marks = targetMarks,
                    priorityTier = tier.rank,
                    priorityScore = score,
                    status = initialStatus,
                    attemptCount = 0,
                    lastError = null,
                    updatedAtEpochMs = now
                )
            }
            dao.insertQueueItemsIgnore(queueItems)
        }
    }

    fun parseSeedAssetJson(rawJson: String): InstantNotesSeedBundleDto {
        return json.decodeFromString(InstantNotesSeedBundleDto.serializer(), rawSeedJsonOrDefault(rawJson))
    }

    private fun rawSeedJsonOrDefault(raw: String): String = raw.ifBlank { "{}" }

    companion object {
        const val SEED_ASSET_PATH = "pregenerated_notes/instant_notes_seed.json"
    }
}
