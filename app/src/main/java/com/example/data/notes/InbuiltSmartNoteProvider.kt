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
import com.example.domain.model.QuestionItem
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
    private var allEntries: List<InbuiltCompendiumEntryDto> = emptyList()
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

        val directSeed = readySeedByQuestionId[question.id]
        if (directSeed != null) {
            val baseNote = directSeed.toDomainNote(question, subjectName, chapterTitle)
            return InbuiltNoteMatch(
                sourceEntryId = "seed:${directSeed.questionId}",
                isDirectTopicMatch = true,
                note = adaptNoteToMarks(baseNote, marksOption)
            )
        }

        val qNorm = normalize(question.originalText)
        val cNorm = normalize(chapterTitle)

        val subjectPool = entriesBySubject[question.subjectId].orEmpty()
        var bestEntry: InbuiltCompendiumEntryDto? = null
        var bestScore = 0

        for (entry in subjectPool) {
            val score = scoreEntry(entry, qNorm, cNorm)
            if (score > bestScore) {
                bestScore = score
                bestEntry = entry
            }
        }

        // If a user added a custom subject or question outside the 4 official TM banks,
        // try matching strong clinical keywords across all compendia before using generic fallback.
        if (bestEntry == null) {
            for (entry in allEntries) {
                val score = scoreKeywordOnly(entry, qNorm)
                if (score >= 12 && score > bestScore) {
                    bestScore = score
                    bestEntry = entry
                }
            }
        }

        if (bestEntry != null && bestScore > 0) {
            val baseNote = bestEntry.toDomainNote(question, subjectName, chapterTitle)
            return InbuiltNoteMatch(
                sourceEntryId = bestEntry.id,
                isDirectTopicMatch = true,
                note = adaptNoteToMarks(baseNote, marksOption)
            )
        }

        val fallback = buildCustomSyllabusFallback(question, subjectName, chapterTitle, marksOption)
        return InbuiltNoteMatch(
            sourceEntryId = "custom_fallback",
            isDirectTopicMatch = false,
            note = adaptNoteToMarks(fallback, marksOption)
        )
    }

    fun adaptNoteToMarks(
        note: SmartExamNote,
        marksOption: ExamMarksOption
    ): SmartExamNote {
        val targetMarks = marksOption.marks
        val noteId = "${note.questionId}_$targetMarks"

        val scaledSections = when (marksOption) {
            ExamMarksOption.TWO -> note.sections.take(2).map { sec ->
                sec.copy(bulletPoints = sec.bulletPoints.take(3))
            }
            ExamMarksOption.THREE -> note.sections.take(3).map { sec ->
                sec.copy(bulletPoints = sec.bulletPoints.take(4))
            }
            ExamMarksOption.FIVE -> note.sections.take(4).map { sec ->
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
                buildFallbackDiagram(
                    noteId = noteId,
                    subjectName = note.subjectName.ifBlank { "MBBS" },
                    chapterTitle = note.chapterTitle.ifBlank { "Syllabus" },
                    questionText = note.originalQuestion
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
            vivaPearls = scaledPearls,
            generationStatus = NoteGenerationStatus.READY_COMPLETE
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

    private fun scoreKeywordOnly(entry: InbuiltCompendiumEntryDto, qNorm: String): Int {
        var score = 0
        for (kw in entry.keywords) {
            val k = normalize(kw)
            if (k.length <= 4) continue
            if (qNorm.contains(k)) score += 12
        }
        return score
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(loadLock) {
            if (loaded) return

            val loadedBySubject = mutableMapOf<String, MutableList<InbuiltCompendiumEntryDto>>()
            val collectedAll = mutableListOf<InbuiltCompendiumEntryDto>()
            val seedMap = mutableMapOf<String, SeededSmartNoteDto>()

            val rawCompendiumFiles = loadCompendiumJsonTexts()
            for (rawText in rawCompendiumFiles) {
                runCatching {
                    json.decodeFromString(InbuiltCompendiumDto.serializer(), rawText)
                }.onSuccess { dto ->
                    if (dto.subjectId.isNotBlank() && dto.entries.isNotEmpty()) {
                        loadedBySubject.getOrPut(dto.subjectId) { mutableListOf() }.addAll(dto.entries)
                        collectedAll.addAll(dto.entries)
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
            allEntries = collectedAll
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
            hasVerifiedBackup = false
        )
    }

    private fun SeededSmartNoteDto.toDomainNote(
        question: QuestionItem,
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
            hasVerifiedBackup = false
        )
    }

    private fun buildCustomSyllabusFallback(
        question: QuestionItem,
        subjectName: String,
        chapterTitle: String,
        marksOption: ExamMarksOption
    ): SmartExamNote {
        val topicLabel = question.originalText.trim().removeSuffix(".")
        val cleanSubject = subjectName.ifBlank { "MBBS" }
        val cleanChapter = chapterTitle.ifBlank { "Syllabus Topic" }
        val noteId = "${question.id}_${marksOption.marks}"

        return SmartExamNote(
            id = noteId,
            questionId = question.id,
            marks = marksOption.marks,
            level1Understand = "$topicLabel is a core $cleanSubject topic under $cleanChapter. Organize your conceptual mental model in four steps: (1) exact definition & anatomical/biochemical basis, (2) why the lesion/disorder develops (etiology & pathogenesis), (3) hallmark clinical/diagnostic features, and (4) definitive management & complications.",
            level2Learn = "For $topicLabel ($cleanSubject — $cleanChapter): Start with precise MBBS textbook terminology and relevant classification/staging. Link etiopathological mechanisms directly to bedside signs, confirmatory investigations, and first-line medical/surgical intervention along with prognosis.",
            sections = listOf(
                ExamNoteSection(
                    heading = "Definition, Etiology & Classification",
                    summary = "Opening exam paragraph defining $topicLabel cleanly.",
                    bulletPoints = listOf(
                        "State concise university-standard definition and clinical classification under $cleanChapter.",
                        "List primary risk factors, causative agents, or anatomical predispositions clearly."
                    ),
                    keyTerms = listOf(cleanSubject, cleanChapter)
                ),
                ExamNoteSection(
                    heading = "Pathogenesis & Clinical Features",
                    summary = "Mechanistic cascade correlated with symptoms and signs.",
                    bulletPoints = listOf(
                        "Trace stepwise disease mechanism from initiating insult to tissue/functional change.",
                        "Enumerate cardinal symptoms, physical/clinical signs, and red-flag complications."
                    ),
                    keyTerms = listOf("Pathogenesis", "Clinical signs")
                ),
                ExamNoteSection(
                    heading = "Investigations & Management",
                    summary = "Diagnostic workup and step-by-step treatment plan.",
                    bulletPoints = listOf(
                        "Mention baseline screening, gold-standard diagnostic test, and differential diagnosis.",
                        "Outline medical/supportive therapy, definitive indications for intervention, and prevention/follow-up."
                    ),
                    keyTerms = listOf("Gold-standard test", "Definitive Rx")
                )
            ),
            comparisonTables = listOf(
                ComparisonTable(
                    title = "Exam Answer Blueprint for $cleanSubject",
                    columns = listOf("Exam Heading", "Key Scoring Focus"),
                    rows = listOf(
                        listOf("Definition & Etiology", "Exact classification + 3–4 main causes"),
                        listOf("Clinical & Diagnosis", "Pathognomonic sign + confirmatory test"),
                        listOf("Management", "First-line drug/dose or surgical step + complications")
                    )
                )
            ),
            flowchart = FlowchartBlock(
                title = "Clinical Evaluation & Management Flow",
                steps = listOf(
                    FlowchartStep(label = "Etiology & Mechanism", detail = cleanChapter, role = "PATHOLOGY"),
                    FlowchartStep(label = "History, Exam & Confirmatory Test", detail = topicLabel.take(64), role = "CLINICAL"),
                    FlowchartStep(label = "Targeted Rx & Follow-up", detail = "Medical/surgical management + prevent complications", role = "TREATMENT")
                )
            ),
            diagrams = listOf(
                buildFallbackDiagram(
                    noteId = noteId,
                    subjectName = cleanSubject,
                    chapterTitle = cleanChapter,
                    questionText = topicLabel
                )
            ),
            vivaPearls = listOf(
                "Always draw at least one neat, labelled schematic or flowchart for $cleanChapter questions.",
                "Optional: Use 'Enhance with AI' or 'Import from Study PDF' anytime to expand custom syllabus questions with your textbook notes."
            ),
            isVerified = false,
            generatedAtEpochMs = INBUILT_TIMESTAMP_MS,
            originalQuestion = question.originalText,
            subjectName = cleanSubject,
            chapterTitle = cleanChapter,
            contentVersion = 1,
            generationStatus = NoteGenerationStatus.READY_COMPLETE,
            lastError = null,
            hasVerifiedBackup = false
        )
    }

    private fun buildFallbackDiagram(
        noteId: String,
        subjectName: String,
        chapterTitle: String,
        questionText: String
    ): MedicalDiagramSpec {
        val shortTopic = questionText.trim().take(52)
        return MedicalDiagramSpec(
            id = "${noteId}_diag_1",
            title = "Structured Clinical & Pathological Schematic",
            category = subjectName,
            caption = "Exam Schematic for $shortTopic ($chapterTitle). Draw boxes with key anatomical, diagnostic, and therapeutic labels.",
            diagramType = "CLINICAL_FLOWCHART",
            nodes = listOf(
                DiagramNodeSpec(
                    id = "fb_1",
                    label = "Anatomy & Etiology",
                    sublabel = chapterTitle,
                    groupOrLayer = subjectName,
                    role = "ANATOMY"
                ),
                DiagramNodeSpec(
                    id = "fb_2",
                    label = "Pathology & Clinical Features",
                    sublabel = shortTopic,
                    groupOrLayer = "Disease Process",
                    role = "PATHOLOGY"
                ),
                DiagramNodeSpec(
                    id = "fb_3",
                    label = "Investigations & Management",
                    sublabel = "Confirmatory diagnosis -> Definitive Rx",
                    groupOrLayer = "Clinical Plan",
                    role = "TREATMENT"
                )
            ),
            edges = listOf(
                DiagramEdgeSpec(fromId = "fb_1", toId = "fb_2", arrowLabel = "Triggers"),
                DiagramEdgeSpec(fromId = "fb_2", toId = "fb_3", arrowLabel = "Workup & Rx")
            ),
            legendItems = listOf(
                "Teal: Baseline structure",
                "Red: Core lesion / signs",
                "Purple: Diagnostic & treatment endpoint"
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
