package com.example.data.notes

import android.content.Context
import com.example.data.ai.GeneratedDiagramDto
import com.example.domain.model.ComparisonTable
import com.example.domain.model.DiagramEdgeSpec
import com.example.domain.model.DiagramNodeSpec
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.FlowchartBlock
import com.example.domain.model.FlowchartStep
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.NoteRelevanceStatus
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.SmartExamNote
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.Normalizer
import java.util.Locale

@Serializable
data class InbuiltCompendiumDto(
    val subjectId: String = "",
    val entries: List<InbuiltCompendiumEntryDto> = emptyList()
)

@Serializable
data class InbuiltCompendiumEntryDto(
    val id: String,
    val chapterTitles: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val level1Understand: String,
    val level2Learn: String,
    val examSections: List<ExamNoteSection> = emptyList(),
    val comparisonTables: List<ComparisonTable> = emptyList(),
    val flowchart: FlowchartBlock? = null,
    val diagrams: List<GeneratedDiagramDto> = emptyList(),
    val vivaPearls: List<String> = emptyList()
)

data class InbuiltNoteMatch(
    val sourceEntryId: String,
    val isDirectTopicMatch: Boolean,
    val note: SmartExamNote
)

/**
 * Resolves offline notes STRICTLY bound to the exact assigned [QuestionItem].
 *
 * Anti-mismatch guarantees:
 * 1. An exact pre-generated seed (`instant_notes_seed.json`) is ONLY used when its `questionId`,
 *    normalized `originalQuestion`, and `QuestionContentValidator` checks all pass.
 * 2. Multi-chapter compendium blobs are NEVER silently substituted as an Exam answer when they
 *    contain unrelated chapter topics or miss any asked question subpart.
 * 3. Every other question receives a strictly question-specific, subpart-ordered offline blueprint
 *    preserving all subparts (A/B/C, 1/2/3, etc.) in exact order with zero cross-topic leakage,
 *    clearly flagged as [NoteRelevanceStatus.OFFLINE_BLUEPRINT] so the user can generate a full
 *    AI university exam answer on demand.
 */
class InbuiltSmartNoteProvider(
    private val context: Context?
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val loadLock = Any()

    @Volatile
    private var loaded = false
    private var entriesBySubject: Map<String, List<InbuiltCompendiumEntryDto>> = emptyMap()
    private var readySeedByQuestionId: Map<String, SeededSmartNoteDto> = emptyMap()

    fun buildInbuiltNote(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): SmartExamNote {
        return resolveNoteWithDiagnostics(
            question = question,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption
        ).note
    }

    fun resolveNoteWithDiagnostics(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): InbuiltNoteMatch {
        ensureLoaded()
        val spec = QuestionContentValidator.parseQuestion(question)

        // 1. Exact questionId seed match (verified against exact question text & relevance validator)
        val directSeed = readySeedByQuestionId[question.id]
        if (directSeed != null &&
            QuestionContentValidator.normalizeText(directSeed.originalQuestion) == spec.normalizedText
        ) {
            val baseNote = directSeed.toDomainNote(question, spec, subjectName, chapterTitle)
            val validation = QuestionContentValidator.validateNoteAgainstQuestion(question, baseNote)
            if (validation.isValid) {
                return InbuiltNoteMatch(
                    sourceEntryId = "seed:${directSeed.questionId}",
                    isDirectTopicMatch = true,
                    note = adaptNoteToMarks(baseNote, marksOption, minRequiredSections = spec.subparts.size)
                        .copy(
                            relevanceStatus = NoteRelevanceStatus.VERIFIED,
                            validationNote = validation.diagnosticSummary
                        )
                )
            }
        }

        // 2. Compendium entry check ONLY if it passes strict question-specific relevance & zero-leak validation
        val qNorm = normalize(question.originalText)
        val cNorm = normalize(chapterTitle)
        val subjectPool = entriesBySubject[question.subjectId].orEmpty()
        var bestValidEntry: Pair<InbuiltCompendiumEntryDto, SmartExamNote>? = null
        var bestScore = 0

        for (entry in subjectPool) {
            val score = scoreEntry(entry, qNorm, cNorm)
            if (score > bestScore && score >= 12) {
                val candidate = entry.toDomainNote(question, spec, subjectName, chapterTitle)
                val validation = QuestionContentValidator.validateNoteAgainstQuestion(question, candidate)
                if (validation.isValid) {
                    bestScore = score
                    bestValidEntry = entry to candidate.copy(
                        relevanceStatus = NoteRelevanceStatus.VERIFIED,
                        validationNote = validation.diagnosticSummary
                    )
                }
            }
        }

        if (bestValidEntry != null) {
            return InbuiltNoteMatch(
                sourceEntryId = bestValidEntry.first.id,
                isDirectTopicMatch = true,
                note = adaptNoteToMarks(
                    note = bestValidEntry.second,
                    marksOption = marksOption,
                    minRequiredSections = spec.subparts.size
                )
            )
        }

        // 3. Strictly question-specific, subpart-ordered offline blueprint (NEVER mixes unrelated chapter topics!)
        val blueprint = buildQuestionSpecificBlueprint(
            question = question,
            spec = spec,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            marksOption = marksOption
        )
        val sourceId = if (question.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS) {
            "custom_fallback"
        } else {
            "question_blueprint:${question.id}"
        }
        return InbuiltNoteMatch(
            sourceEntryId = sourceId,
            isDirectTopicMatch = false,
            note = adaptNoteToMarks(
                note = blueprint,
                marksOption = marksOption,
                minRequiredSections = spec.subparts.size
            )
        )
    }

    fun adaptNoteToMarks(
        note: SmartExamNote,
        marksOption: ExamMarksOption,
        minRequiredSections: Int = 1
    ): SmartExamNote {
        val targetMarks = marksOption.marks
        val noteId = "${note.questionId}_$targetMarks"
        val floorSections = minRequiredSections.coerceAtLeast(1)

        val scaledSections = when (marksOption) {
            ExamMarksOption.TWO -> note.sections.take(maxOf(2, floorSections)).map { sec ->
                sec.copy(bulletPoints = sec.bulletPoints.take(3))
            }
            ExamMarksOption.THREE -> note.sections.take(maxOf(3, floorSections)).map { sec ->
                sec.copy(bulletPoints = sec.bulletPoints.take(4))
            }
            ExamMarksOption.FIVE -> note.sections.take(maxOf(4, floorSections)).map { sec ->
                sec.copy(bulletPoints = sec.bulletPoints.take(6))
            }
            ExamMarksOption.TEN, ExamMarksOption.FIFTEEN -> note.sections
        }.ifEmpty { note.sections }

        val scaledTables = when (marksOption) {
            ExamMarksOption.TWO, ExamMarksOption.THREE -> note.comparisonTables.take(1)
            ExamMarksOption.FIVE, ExamMarksOption.TEN, ExamMarksOption.FIFTEEN -> note.comparisonTables
        }

        val scaledFlowchart = when (marksOption) {
            ExamMarksOption.TWO -> null
            ExamMarksOption.THREE, ExamMarksOption.FIVE, ExamMarksOption.TEN, ExamMarksOption.FIFTEEN -> note.flowchart
        }

        val rawDiagrams = note.diagrams.ifEmpty {
            listOf(
                buildQuestionSpecificDiagram(
                    noteId = noteId,
                    subjectName = note.subjectName.ifBlank { "MBBS" },
                    chapterTitle = note.chapterTitle.ifBlank { "Syllabus" },
                    questionText = note.originalQuestion,
                    subparts = QuestionContentValidator.extractSubparts(note.originalQuestion).first
                )
            )
        }
        val scaledDiagrams = when (marksOption) {
            ExamMarksOption.TWO, ExamMarksOption.THREE -> rawDiagrams.take(1)
            ExamMarksOption.FIVE -> rawDiagrams.take(2)
            ExamMarksOption.TEN, ExamMarksOption.FIFTEEN -> rawDiagrams
        }.mapIndexed { idx, spec ->
            spec.copy(id = "${noteId}_diag_${idx + 1}")
        }

        val scaledPearls = when (marksOption) {
            ExamMarksOption.TWO -> note.vivaPearls.take(2)
            ExamMarksOption.THREE -> note.vivaPearls.take(3)
            ExamMarksOption.FIVE -> note.vivaPearls.take(4)
            ExamMarksOption.TEN, ExamMarksOption.FIFTEEN -> note.vivaPearls
        }.ifEmpty { note.vivaPearls }

        return note.copy(
            id = noteId,
            marks = targetMarks,
            sections = scaledSections,
            comparisonTables = scaledTables,
            flowchart = scaledFlowchart,
            diagrams = scaledDiagrams,
            vivaPearls = scaledPearls
        )
    }

    private fun scoreEntry(
        entry: InbuiltCompendiumEntryDto,
        qNorm: String,
        cNorm: String
    ): Int {
        var score = 0
        for (kw in entry.keywords) {
            val k = normalize(kw)
            if (k.isEmpty()) continue
            if (k.length <= 4) {
                val pattern = Regex("\\b${Regex.escape(k)}\\b")
                if (pattern.containsMatchIn(qNorm)) {
                    score += 10
                } else if (pattern.containsMatchIn(cNorm)) {
                    score += 2
                }
            } else {
                if (qNorm.contains(k)) {
                    score += 12
                } else if (cNorm.contains(k)) {
                    score += 3
                }
            }
        }
        for (ct in entry.chapterTitles) {
            val ctn = normalize(ct)
            if (ctn.isNotEmpty() && (cNorm.contains(ctn) || ctn.contains(cNorm))) {
                score += 6
            }
        }
        return score
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(loadLock) {
            if (loaded) return

            val loadedBySubject = mutableMapOf<String, MutableList<InbuiltCompendiumEntryDto>>()
            val seedMap = mutableMapOf<String, SeededSmartNoteDto>()

            val rawCompendiumFiles = loadCompendiumJsonTexts()
            for (rawText in rawCompendiumFiles) {
                runCatching {
                    json.decodeFromString(InbuiltCompendiumDto.serializer(), rawText)
                }.onSuccess { dto ->
                    if (dto.subjectId.isNotBlank() && dto.entries.isNotEmpty()) {
                        loadedBySubject.getOrPut(dto.subjectId) { mutableListOf() }.addAll(dto.entries)
                    }
                }
            }

            val seedRaw = loadSeedAssetText()
            if (!seedRaw.isNullOrBlank()) {
                runCatching {
                    json.decodeFromString(InstantNotesSeedBundleDto.serializer(), seedRaw)
                }.onSuccess { bundle ->
                    for (note in bundle.notes) {
                        if (note.generationStatus == NoteGenerationStatus.READY_COMPLETE.name) {
                            seedMap[note.questionId] = note
                        }
                    }
                }
            }

            entriesBySubject = loadedBySubject
            readySeedByQuestionId = seedMap
            loaded = true
        }
    }

    private fun loadCompendiumJsonTexts(): List<String> {
        val assetManager = context?.assets
        if (assetManager != null) {
            val assetNames = runCatching {
                assetManager.list(ASSET_DIR)
                    .orEmpty()
                    .filter { it.startsWith(COMPENDIUM_PREFIX) && it.endsWith(".json") }
                    .sorted()
            }.getOrDefault(emptyList())

            val loadedAssets = assetNames.mapNotNull { fileName ->
                runCatching {
                    assetManager.open("$ASSET_DIR/$fileName").bufferedReader().use { it.readText() }
                }.getOrNull()
            }
            if (loadedAssets.isNotEmpty()) return loadedAssets
        }

        val dir = resolveLocalAssetsDir() ?: return emptyList()
        return dir.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.startsWith(COMPENDIUM_PREFIX) && it.name.endsWith(".json") }
            .sortedBy { it.name }
            .mapNotNull { file -> runCatching { file.readText() }.getOrNull() }
    }

    private fun loadSeedAssetText(): String? {
        val assetManager = context?.assets
        if (assetManager != null) {
            val fromAsset = runCatching {
                assetManager.open(PreGeneratedNotesSeeder.SEED_ASSET_PATH).bufferedReader().use { it.readText() }
            }.getOrNull()
            if (!fromAsset.isNullOrBlank()) return fromAsset
        }

        val dir = resolveLocalAssetsDir() ?: return null
        val seedFile = File(dir, SEED_FILE_NAME)
        return if (seedFile.isFile) runCatching { seedFile.readText() }.getOrNull() else null
    }

    private fun resolveLocalAssetsDir(): File? {
        val candidates = listOf(
            File("app/src/main/assets/$ASSET_DIR"),
            File("src/main/assets/$ASSET_DIR")
        )
        return candidates.firstOrNull { it.isDirectory }
    }

    private fun InbuiltCompendiumEntryDto.toDomainNote(
        question: QuestionItem,
        spec: ParsedQuestionSpec,
        subjectName: String,
        chapterTitle: String
    ): SmartExamNote {
        val baseId = "${question.id}_base"
        val mappedDiagrams = diagrams.mapIndexed { idx, dto ->
            MedicalDiagramSpec(
                id = "${baseId}_diag_${idx + 1}",
                title = dto.title,
                category = dto.category,
                caption = dto.caption,
                diagramType = dto.diagramType,
                nodes = dto.nodes,
                edges = dto.edges,
                legendItems = dto.legendItems,
                localImagePath = null
            )
        }
        return SmartExamNote(
            id = baseId,
            questionId = question.id,
            marks = 10,
            level1Understand = level1Understand,
            level2Learn = level2Learn,
            sections = examSections,
            comparisonTables = comparisonTables,
            flowchart = flowchart,
            diagrams = mappedDiagrams,
            vivaPearls = vivaPearls,
            isVerified = question.answerStatus.name == "COMPLETED",
            generatedAtEpochMs = INBUILT_TIMESTAMP_MS,
            originalQuestion = question.originalText,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            contentVersion = 1,
            generationStatus = NoteGenerationStatus.READY_COMPLETE,
            lastError = null,
            hasVerifiedBackup = false,
            subjectId = question.subjectId,
            syllabusVersion = spec.syllabusVersion,
            questionFingerprint = spec.questionFingerprint,
            relevanceStatus = NoteRelevanceStatus.VERIFIED
        )
    }

    private fun SeededSmartNoteDto.toDomainNote(
        question: QuestionItem,
        spec: ParsedQuestionSpec,
        subjectName: String,
        chapterTitle: String
    ): SmartExamNote {
        val baseId = "${question.id}_seed"
        val mappedDiagrams = diagrams.mapIndexed { idx, dto ->
            MedicalDiagramSpec(
                id = "${baseId}_diag_${idx + 1}",
                title = dto.title,
                category = dto.category,
                caption = dto.caption,
                diagramType = dto.diagramType,
                nodes = dto.nodes,
                edges = dto.edges,
                legendItems = dto.legendItems,
                localImagePath = null
            )
        }
        return SmartExamNote(
            id = baseId,
            questionId = question.id,
            marks = marks,
            level1Understand = level1Understand,
            level2Learn = level2Learn,
            sections = examSections,
            comparisonTables = comparisonTables,
            flowchart = flowchart,
            diagrams = mappedDiagrams,
            vivaPearls = vivaPearls,
            isVerified = isVerified,
            generatedAtEpochMs = INBUILT_TIMESTAMP_MS,
            originalQuestion = question.originalText,
            subjectName = subjectName.ifBlank { this.subjectName },
            chapterTitle = chapterTitle.ifBlank { this.chapterTitle },
            contentVersion = 1,
            generationStatus = NoteGenerationStatus.READY_COMPLETE,
            lastError = null,
            hasVerifiedBackup = false,
            subjectId = question.subjectId,
            syllabusVersion = spec.syllabusVersion,
            questionFingerprint = spec.questionFingerprint,
            relevanceStatus = NoteRelevanceStatus.VERIFIED
        )
    }

    /**
     * Generates a strictly question-scoped, subpart-preserving offline blueprint.
     * Guarantees every subpart (A, B, C...) appears in exact order and NEVER mixes in
     * unrelated topics from the same chapter.
     */
    private fun buildQuestionSpecificBlueprint(
        question: QuestionItem,
        spec: ParsedQuestionSpec,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): SmartExamNote {
        val cleanSubject = subjectName.ifBlank { "MBBS" }
        val cleanChapter = chapterTitle.ifBlank { "Syllabus Topic" }
        val exactQ = spec.exactQuestionText
        val noteId = "${question.id}_${marksOption.marks}"
        val orderedParts = spec.subparts.ifEmpty {
            listOf(QuestionSubpart("A", exactQ, 0, spec.coreTopicTerms))
        }

        val subpartOutlineText = orderedParts.joinToString("; ") { part ->
            if (orderedParts.size > 1) "${part.label}) ${part.text}" else part.text
        }

        val examSections = orderedParts.mapIndexed { idx, part ->
            val heading = if (orderedParts.size > 1) {
                "${idx + 1}. Part ${part.label} — ${part.text.removeSuffix(".")}"
            } else {
                "1. ${part.text.removeSuffix(".")}"
            }
            val subpartFocus = inferSubpartGuidance(part.text, cleanSubject)
            ExamNoteSection(
                heading = heading,
                summary = "Dedicated ${marksOption.label} exam section answering: ${part.text}",
                bulletPoints = listOf(
                    subpartFocus,
                    "Keep this section strictly scoped to '${part.text.removeSuffix(".")}' — do not substitute neighbouring chapter topics.",
                    "Tap 'Generate Exact Answer with AI' above to populate complete textbook definitions, classifications, and scoring points for this exact subpart."
                ),
                keyTerms = part.keywords.take(4).map { kw ->
                    kw.replaceFirstChar { it.titlecase(Locale.US) }
                }.ifEmpty { listOf(cleanSubject) }
            )
        }

        val marksPerPart = if (orderedParts.isNotEmpty()) {
            val base = (marksOption.marks.toFloat() / orderedParts.size).let {
                if (it % 1f == 0f) "${it.toInt()}M" else String.format(Locale.US, "%.1fM", it)
            }
            base
        } else {
            "${marksOption.marks}M"
        }

        val allocationTable = ComparisonTable(
            title = "${marksOption.label} Subpart Answer Plan (${question.id})",
            columns = listOf("Subpart", "Exact Question Requirement", "Target Weight"),
            rows = orderedParts.map { part ->
                listOf(
                    if (orderedParts.size > 1) "Part ${part.label}" else "Main",
                    part.text.take(96),
                    marksPerPart
                )
            }
        )

        val flowchart = FlowchartBlock(
            title = "Exact Subpart Sequence for ${marksOption.label} Answer",
            steps = orderedParts.mapIndexed { idx, part ->
                FlowchartStep(
                    label = if (orderedParts.size > 1) "Part ${part.label}" else "Step ${idx + 1}",
                    detail = part.text.take(72),
                    role = when (idx % 4) {
                        0 -> "ANATOMY"
                        1 -> "PATHOLOGY"
                        2 -> "CLINICAL"
                        else -> "TREATMENT"
                    }
                )
            }
        )

        return SmartExamNote(
            id = noteId,
            questionId = question.id,
            marks = marksOption.marks,
            level1Understand = "Exact question focus ($cleanSubject • $cleanChapter): $subpartOutlineText. " +
                "This offline blueprint strictly isolates your assigned question and its ${orderedParts.size} ordered part(s) without mixing unrelated chapter topics. " +
                "Tap 'Generate Exact Answer with AI' to generate full plain-English explanations tailored specifically to every subpart.",
            level2Learn = "Structured study plan for $exactQ ($cleanSubject — $cleanChapter): " +
                orderedParts.joinToString(" -> ") { part ->
                    if (orderedParts.size > 1) "${part.label}) ${part.text}" else part.text
                } +
                ". Generate with AI (or import from your study PDF) to store verified university-depth explanations against question ID ${question.id}.",
            sections = examSections,
            comparisonTables = listOf(allocationTable),
            flowchart = flowchart,
            diagrams = listOf(
                buildQuestionSpecificDiagram(
                    noteId = noteId,
                    subjectName = cleanSubject,
                    chapterTitle = cleanChapter,
                    questionText = exactQ,
                    subparts = orderedParts
                )
            ),
            vivaPearls = listOf(
                "Answer all ${orderedParts.size} asked part(s) in exact sequence: ${orderedParts.joinToString(", ") { it.label }}.",
                "Stick strictly to the exact question prompt; avoid filling exam space with unrelated topics from $cleanChapter.",
                "Tap 'Generate Exact Answer with AI' to save a validated ${marksOption.label} university model answer offline."
            ),
            isVerified = false,
            generatedAtEpochMs = INBUILT_TIMESTAMP_MS,
            originalQuestion = question.originalText,
            subjectName = cleanSubject,
            chapterTitle = cleanChapter,
            contentVersion = 1,
            generationStatus = NoteGenerationStatus.READY_COMPLETE,
            lastError = null,
            hasVerifiedBackup = false,
            subjectId = question.subjectId,
            syllabusVersion = spec.syllabusVersion,
            questionFingerprint = spec.questionFingerprint,
            relevanceStatus = NoteRelevanceStatus.OFFLINE_BLUEPRINT,
            validationNote = "Offline subpart-aligned blueprint for question ${question.id}. Tap 'Generate Exact Answer with AI' for full textbook-depth university answers."
        )
    }

    private fun inferSubpartGuidance(subpartText: String, subjectName: String): String {
        val lower = subpartText.lowercase(Locale.US)
        return when {
            "define" in lower || "definition" in lower ->
                "Open with the exact standard textbook / WHO / NMC-accepted verbatim definition for this subpart."
            "concept" in lower || "changing" in lower || "evolution" in lower ->
                "Present each historical/conceptual model sequentially with its core premise and limitations."
            "dimension" in lower || "component" in lower || "determinant" in lower ->
                "Enumerate every recognized dimension/component under bold subheadings with concise $subjectName examples."
            "classif" in lower || "type" in lower || "grading" in lower || "stag" in lower ->
                "Provide the standard university classification/staging clearly in structured sub-bullets or a table."
            "manage" in lower || "treatment" in lower || "strategy" in lower || "prevent" in lower ->
                "Detail stepwise medical/surgical/preventive management with first-line regimens, doses, and follow-up."
            "complication" in lower || "sequel" in lower ->
                "Group complications logically (early vs late or local vs systemic) and highlight examiner red flags."
            "clinical" in lower || "c/f" in lower || "sign" in lower || "symptom" in lower ->
                "Organize cardinal symptoms, bedside physical signs, and pathognomonic findings point-wise."
            else ->
                "Address '${subpartText.removeSuffix(".")}' directly using structured $subjectName university headings and examiner keywords."
        }
    }

    private fun buildQuestionSpecificDiagram(
        noteId: String,
        subjectName: String,
        chapterTitle: String,
        questionText: String,
        subparts: List<QuestionSubpart>
    ): MedicalDiagramSpec {
        val shortTopic = questionText.trim().take(54)
        val nodes = if (subparts.size >= 2) {
            subparts.take(5).mapIndexed { idx, part ->
                DiagramNodeSpec(
                    id = "sp_${idx + 1}",
                    label = "Part ${part.label}",
                    sublabel = part.text.take(44),
                    groupOrLayer = subjectName,
                    role = when (idx % 4) {
                        0 -> "ANATOMY"
                        1 -> "PATHOLOGY"
                        2 -> "CLINICAL"
                        else -> "TREATMENT"
                    }
                )
            }
        } else {
            listOf(
                DiagramNodeSpec(
                    id = "sp_1",
                    label = "Core Concept",
                    sublabel = shortTopic.take(44),
                    groupOrLayer = chapterTitle,
                    role = "ANATOMY"
                ),
                DiagramNodeSpec(
                    id = "sp_2",
                    label = "Key Mechanisms / Criteria",
                    sublabel = "Exam headings & key terms",
                    groupOrLayer = subjectName,
                    role = "CLINICAL"
                ),
                DiagramNodeSpec(
                    id = "sp_3",
                    label = "Clinical / Practical Focus",
                    sublabel = "Applied summary & viva point",
                    groupOrLayer = "Exam Presentation",
                    role = "TREATMENT"
                )
            )
        }
        val edges = nodes.zipWithNext { a, b ->
            DiagramEdgeSpec(fromId = a.id, toId = b.id, arrowLabel = "Next")
        }

        return MedicalDiagramSpec(
            id = "${noteId}_diag_1",
            title = "Answer Structure Map: ${shortTopic.take(40)}",
            category = subjectName,
            caption = "Draw in Exam: Neat schematic aligned strictly to '$shortTopic'. Generate with AI to render a full textbook-labelled diagram.",
            diagramType = "CLINICAL_ALGORITHM",
            nodes = nodes,
            edges = edges,
            legendItems = listOf(
                "Strictly scoped to assigned question parts",
                "Zero unrelated chapter topics mixed in"
            ),
            localImagePath = null
        )
    }

    private fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFKD)
        val ascii = COMBINING_MARKS_REGEX.replace(decomposed, "")
        return NON_ALNUM_REGEX.replace(ascii.lowercase(Locale.ROOT), " ").trim()
    }

    companion object {
        private const val ASSET_DIR = "pregenerated_notes"
        private const val COMPENDIUM_PREFIX = "inbuilt_compendium_"
        private const val SEED_FILE_NAME = "instant_notes_seed.json"
        private const val INBUILT_TIMESTAMP_MS = 1_760_000_000_000L
        private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
    }
}
