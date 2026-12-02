package com.example.data.importer

import android.content.Context
import com.example.data.local.ChapterEntity
import com.example.data.local.MedAsDao
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionLinkEntity
import com.example.data.local.TmImportBatchEntity
import com.example.domain.model.AnswerStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionLinkType
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.TmImportBatch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Locale

@Serializable
data class TmQuestionBankAssetDto(
    val batchId: String,
    val subjectId: String,
    val sourceTitle: String,
    val edition: String,
    val chapters: List<TmChapterDto>
)

@Serializable
data class TmChapterDto(
    val title: String,
    val questions: List<TmQuestionDto>
)

@Serializable
data class TmQuestionDto(
    val type: String,
    val stars: String = "",
    val text: String,
    val marksHint: String? = null,
    val remarks: String? = null,
    val page: Int = 0
)

class TmQuestionBankImporter(
    private val context: Context?,
    private val dao: MedAsDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun importBundledOfficialBanks() {
        val assetManager = context?.assets ?: return
        var newlyImportedAny = false

        for (assetPath in OFFICIAL_ASSET_PATHS) {
            val rawJson = assetManager.open(assetPath).bufferedReader().use { it.readText() }
            val dto = parseTmBankJson(rawJson)
            val existingBatch = dao.getImportBatchById(dto.batchId)
            val existingCountForBatch = if (existingBatch != null) {
                dao.countQuestionsByBatch(dto.batchId)
            } else {
                0
            }

            if (existingBatch == null || existingCountForBatch == 0) {
                persistBankDto(
                    dto = dto,
                    isBundledOfficial = true,
                    sourceType = QuestionSourceType.TM_ORIGINAL
                )
                newlyImportedAny = true
            }
        }

        if (newlyImportedAny || dao.getTotalLinkCountSync() == 0) {
            rebuildSimilarityLinks()
        }
    }

    suspend fun importCustomTmText(
        subjectId: String,
        sourceTitle: String,
        rawText: String
    ): Result<TmImportBatch> {
        return runCatching {
            val cleanTitle = sourceTitle.trim().ifBlank { "Custom TM Import" }
            val contentHash = sha256Short(subjectId + ":" + rawText.trim())
            val batchId = "custom_$contentHash"

            val existingBatch = dao.getImportBatchById(batchId)
            if (existingBatch != null) {
                throw IllegalStateException(
                    "\"${existingBatch.sourceTitle}\" has already been imported for this subject."
                )
            }

            val dto = parseCustomTmText(
                batchId = batchId,
                subjectId = subjectId,
                sourceTitle = cleanTitle,
                rawText = rawText
            )

            val insertedCount = persistBankDto(
                dto = dto,
                isBundledOfficial = false,
                sourceType = QuestionSourceType.TM_ORIGINAL
            )
            rebuildSimilarityLinks()

            TmImportBatch(
                id = dto.batchId,
                subjectId = dto.subjectId,
                sourceTitle = dto.sourceTitle,
                edition = dto.edition,
                totalQuestionsParsed = insertedCount,
                importedAtEpochMs = System.currentTimeMillis(),
                isBundledOfficial = false
            )
        }
    }

    suspend fun rebuildSimilarityLinks() {
        val allQuestions = dao.getAllQuestionsSync()
        val links = QuestionSimilarityDetector.detectLinks(allQuestions)
        if (links.isNotEmpty()) {
            dao.insertQuestionLinksIgnore(links)
        }
    }

    private suspend fun persistBankDto(
        dto: TmQuestionBankAssetDto,
        isBundledOfficial: Boolean,
        sourceType: QuestionSourceType
    ): Int {
        val existingChapters = dao.getChaptersBySubjectSync(dto.subjectId).toMutableList()
        val existingByTitle = existingChapters.associateBy { it.title.trim().lowercase(Locale.ROOT) }.toMutableMap()
        var nextChapterOrder = dao.maxChapterOrder(dto.subjectId)

        val chaptersToInsert = mutableListOf<ChapterEntity>()
        val chapterIdByIndex = mutableMapOf<Int, String>()

        dto.chapters.forEachIndexed { idx, chapterDto ->
            val cleanTitle = chapterDto.title.trim()
            val normalizedKey = cleanTitle.lowercase(Locale.ROOT)
            val existing = existingByTitle[normalizedKey]
            if (existing != null) {
                chapterIdByIndex[idx] = existing.id
            } else {
                nextChapterOrder += 1
                val newChapterId = "${dto.batchId}_ch_${idx + 1}"
                val entity = ChapterEntity(
                    id = newChapterId,
                    subjectId = dto.subjectId,
                    title = cleanTitle,
                    orderIndex = nextChapterOrder,
                    isCustom = !isBundledOfficial
                )
                chaptersToInsert.add(entity)
                existingByTitle[normalizedKey] = entity
                chapterIdByIndex[idx] = newChapterId
            }
        }

        if (chaptersToInsert.isNotEmpty()) {
            dao.insertChaptersIgnore(chaptersToInsert)
        }

        val existingSubjectKeys = dao.getQuestionsBySubjectSync(dto.subjectId)
            .map { "${it.chapterId}|${it.normalizedKey}" }
            .toMutableSet()

        val questionsToInsert = mutableListOf<QuestionEntity>()
        var globalQuestionOrder = 0

        dto.chapters.forEachIndexed { chIdx, chapterDto ->
            val chapterId = chapterIdByIndex[chIdx] ?: return@forEachIndexed
            chapterDto.questions.forEach { qDto ->
                globalQuestionOrder += 1
                val trimmedText = qDto.text.trim()
                if (trimmedText.isEmpty()) return@forEach

                val format = parseQuestionFormat(qDto.type)
                val exactStars = qDto.stars.trim()
                val starCount = exactStars.count { it == '*' || it == '★' }
                val normKey = normalizeQuestionKey(trimmedText)

                // Prevent duplicate insertion of identical normalized text inside the same chapter during custom imports
                if (!isBundledOfficial && !existingSubjectKeys.add("$chapterId|$normKey")) {
                    return@forEach
                }

                val tags = inferCategoryTags(
                    text = trimmedText,
                    questionType = format,
                    starCount = starCount
                )

                val entity = QuestionEntity(
                    id = "${dto.batchId}_q_$globalQuestionOrder",
                    subjectId = dto.subjectId,
                    chapterId = chapterId,
                    topicId = null,
                    importBatchId = dto.batchId,
                    sourceType = sourceType.name,
                    originalText = trimmedText,
                    normalizedKey = normKey,
                    questionType = format.name,
                    starCount = starCount,
                    originalStarMark = exactStars,
                    importanceLabel = importanceLabelForStars(starCount, exactStars),
                    marksHint = qDto.marksHint?.trim()?.takeIf { it.isNotEmpty() },
                    remarks = qDto.remarks?.trim()?.takeIf { it.isNotEmpty() },
                    categoryTags = tags.joinToString("|"),
                    sourcePage = qDto.page,
                    orderIndex = globalQuestionOrder,
                    answerStatus = AnswerStatus.PENDING.name,
                    isBookmarked = false
                )
                questionsToInsert.add(entity)
            }
        }

        if (questionsToInsert.isNotEmpty()) {
            dao.insertQuestionsIgnore(questionsToInsert)
        }

        dao.insertImportBatchIgnore(
            TmImportBatchEntity(
                id = dto.batchId,
                subjectId = dto.subjectId,
                sourceTitle = dto.sourceTitle,
                edition = dto.edition,
                totalQuestionsParsed = questionsToInsert.size,
                importedAtEpochMs = System.currentTimeMillis(),
                isBundledOfficial = isBundledOfficial
            )
        )

        return questionsToInsert.size
    }

    fun parseTmBankJson(jsonString: String): TmQuestionBankAssetDto {
        return json.decodeFromString(TmQuestionBankAssetDto.serializer(), jsonString)
    }

    companion object {
        val OFFICIAL_ASSET_PATHS = listOf(
            "tm_qbank/ophthalmology_tm_1e.json",
            "tm_qbank/ent_tm_1e.json",
            "tm_qbank/fmt_tm_1e.json",
            "tm_qbank/spm_tm_2e.json"
        )

        private val STAR_PREFIX_REGEX = Regex("""^([*★]+)\s*(.+)$""")
        private val NUMBER_PREFIX_REGEX = Regex("""^\d+[.)]\s*(.+)$""")
        private val MARKS_HINT_REGEX = Regex("""\((\d+(?:/\d+)?\s*M(?:arks)?|Probably\s+LAQ)\)""", RegexOption.IGNORE_CASE)
        private val CHAPTER_HEADER_REGEX = Regex("""^(?:#+\s*|CHAPTER\s*[:\-]\s*|UNIT\s*[:\-]\s*)(.+)$""", RegexOption.IGNORE_CASE)

        fun parseQuestionFormat(rawType: String): QuestionFormatType {
            return when (rawType.trim().uppercase(Locale.ROOT)) {
                "LAQ" -> QuestionFormatType.LAQ
                "VSAQ" -> QuestionFormatType.VSAQ
                else -> QuestionFormatType.SAQ_VSAQ
            }
        }

        fun importanceLabelForStars(starCount: Int, originalStarMark: String): String {
            return when {
                starCount >= 5 -> "Most Repeated (${originalStarMark.ifBlank { "*****" }})"
                starCount in 3..4 -> "Repeated (${originalStarMark})"
                starCount in 1..2 -> "Important (${originalStarMark})"
                else -> "Minor Topic"
            }
        }

        fun normalizeQuestionKey(text: String): String {
            return text.lowercase(Locale.ROOT)
                .replace(Regex("""[*★]"""), " ")
                .replace(Regex("""\b(?:write\s+(?:in\s+detail\s+about|a\s+short\s+note\s+on|briefly\s+about)|add\s+a\s+note\s+on|discuss\s+about|describe|define|enumerate|classify|explain|mention)\b"""), " ")
                .replace(Regex("""(?:^|\n)\s*[a-zA-Z]\)\s*"""), " ")
                .replace(Regex("""[^a-z0-9\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        fun inferCategoryTags(
            text: String,
            questionType: QuestionFormatType,
            starCount: Int
        ): List<String> {
            val lower = text.lowercase(Locale.ROOT)
            val tags = linkedSetOf<String>()

            tags.add(
                when (questionType) {
                    QuestionFormatType.LAQ -> "LAQ"
                    QuestionFormatType.VSAQ -> "VSAQ"
                    QuestionFormatType.SAQ_VSAQ -> "SAQ"
                }
            )
            if (starCount >= 5) {
                tags.add("High-Yield")
            }
            if (Regex("""\b(define|definition|what is)\b""").containsMatchIn(lower)) {
                tags.add("Definition")
            }
            if (Regex("""\b(classif\w*|types of|staging|grading)\b""").containsMatchIn(lower)) {
                tags.add("Classification")
            }
            if (Regex("""\b(differentiat\w*|difference\w*|v/s|vs|compare|distinguish)\b""").containsMatchIn(lower)) {
                tags.add("Difference")
            }
            if (Regex("""\b(diagram|draw|labelled|curves?|schema\w*)\b""").containsMatchIn(lower)) {
                tags.add("Diagram-Based")
            }
            if (Regex("""\b(clinical|management|treatment|c/f|diagnos\w*|investigation\w*|complication\w*|etiolog\w*|aetiolog\w*|pathogenesis|signs|symptoms)\b""").containsMatchIn(lower)) {
                tags.add("Clinical")
            }
            if (Regex("""\b(short note|add a note|write briefly|brief note)\b""").containsMatchIn(lower) ||
                (questionType != QuestionFormatType.LAQ && text.length <= 75)
            ) {
                tags.add("Short Note")
            }

            return tags.toList()
        }

        fun parseCustomTmText(
            batchId: String,
            subjectId: String,
            sourceTitle: String,
            rawText: String
        ): TmQuestionBankAssetDto {
            val lines = rawText.lines()
            var currentChapterTitle = "Imported Chapter"
            var currentType = "SAQ_VSAQ"

            val chapterMap = linkedMapOf<String, MutableList<TmQuestionDto>>()

            for (rawLine in lines) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue

                val upper = line.uppercase(Locale.ROOT)
                when {
                    upper == "LAQ" || upper.startsWith("LONG ANSWER") -> {
                        currentType = "LAQ"
                        continue
                    }
                    upper == "SAQ" || upper == "SAQ/VSAQ" || upper.startsWith("SHORT ANSWER") -> {
                        currentType = "SAQ_VSAQ"
                        continue
                    }
                    upper == "VSAQ" || upper.startsWith("VERY SHORT ANSWER") -> {
                        currentType = "VSAQ"
                        continue
                    }
                }

                val chapterMatch = CHAPTER_HEADER_REGEX.matchEntire(line)
                if (chapterMatch != null) {
                    currentChapterTitle = chapterMatch.groupValues[1].trim()
                    continue
                }

                var remainder = line
                var starMark = ""

                val numMatch = NUMBER_PREFIX_REGEX.matchEntire(remainder)
                if (numMatch != null) {
                    remainder = numMatch.groupValues[1].trim()
                }

                val starMatch = STAR_PREFIX_REGEX.matchEntire(remainder)
                if (starMatch != null) {
                    starMark = starMatch.groupValues[1].replace('★', '*')
                    remainder = starMatch.groupValues[2].trim()
                }

                if (remainder.isBlank()) continue

                val marksHint = MARKS_HINT_REGEX.find(remainder)?.groupValues?.getOrNull(1)
                val list = chapterMap.getOrPut(currentChapterTitle) { mutableListOf() }
                list.add(
                    TmQuestionDto(
                        type = currentType,
                        stars = starMark,
                        text = remainder,
                        marksHint = marksHint,
                        remarks = null,
                        page = 1
                    )
                )
            }

            val chapters = chapterMap.map { (title, questions) ->
                TmChapterDto(title = title, questions = questions)
            }

            if (chapters.sumOf { it.questions.size } == 0) {
                throw IllegalArgumentException(
                    "No readable questions found in \"$sourceTitle\". Include one question per line (optional # Chapter headings and leading * stars)."
                )
            }

            return TmQuestionBankAssetDto(
                batchId = batchId,
                subjectId = subjectId,
                sourceTitle = sourceTitle,
                edition = "User Import",
                chapters = chapters
            )
        }

        private fun sha256Short(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return bytes.take(6).joinToString("") { "%02x".format(it) }
        }
    }
}

object QuestionSimilarityDetector {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "about", "from", "into", "what", "are", "how",
        "write", "detail", "short", "note", "notes", "mention", "add", "describe",
        "discuss", "define", "classify", "explain", "enumerate", "types", "causes",
        "management", "treatment", "clinical", "features", "complications", "etiology",
        "aetiology", "pathogenesis", "diagnosis", "investigations", "different", "between",
        "briefly", "suitable", "example", "examples", "role", "uses", "advantages",
        "disadvantages", "indications", "contraindications", "prevention", "control"
    )

    fun tokenizeMedicalTerms(normalizedKey: String): Set<String> {
        return normalizedKey.split(' ')
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()
    }

    fun detectLinks(questions: List<QuestionEntity>): List<QuestionLinkEntity> {
        if (questions.size < 2) return emptyList()

        val tokensById = HashMap<String, Set<String>>(questions.size)
        val invertedIndex = HashMap<String, MutableList<Int>>(questions.size * 2)

        questions.forEachIndexed { index, q ->
            val tokens = tokenizeMedicalTerms(q.normalizedKey)
            tokensById[q.id] = tokens
            for (token in tokens) {
                invertedIndex.getOrPut(token) { mutableListOf() }.add(index)
            }
        }

        val links = ArrayList<QuestionLinkEntity>()
        val seenPairs = HashSet<String>()

        questions.forEachIndexed { idxA, qA ->
            val tokensA = tokensById[qA.id].orEmpty()
            if (tokensA.isEmpty() && qA.normalizedKey.length < 4) return@forEachIndexed

            val candidateIndices = HashSet<Int>()
            for (token in tokensA) {
                val postings = invertedIndex[token] ?: continue
                if (postings.size <= 45) {
                    candidateIndices.addAll(postings)
                }
            }

            for (idxB in candidateIndices) {
                if (idxB <= idxA) continue
                val qB = questions[idxB]
                val pairKey = "${qA.id}|${qB.id}"
                if (!seenPairs.add(pairKey)) continue

                val isExactKey = qA.normalizedKey.length >= 5 && qA.normalizedKey == qB.normalizedKey
                val tokensB = tokensById[qB.id].orEmpty()
                val sharedCount = tokensA.count { it in tokensB }
                val unionCount = tokensA.size + tokensB.size - sharedCount
                val minSize = minOf(tokensA.size, tokensB.size)
                val jaccard = if (unionCount > 0) sharedCount.toFloat() / unionCount.toFloat() else 0f
                val isSubsetConceptMatch = minSize >= 2 && sharedCount == minSize

                val sameSubject = qA.subjectId == qB.subjectId
                val linkType: QuestionLinkType?
                val score: Float
                val note: String

                when {
                    isExactKey && !sameSubject -> {
                        linkType = QuestionLinkType.CROSS_SUBJECT
                        score = 1.0f
                        note = "Same core topic appears in another subject."
                    }
                    isExactKey -> {
                        linkType = QuestionLinkType.EXACT_DUPLICATE
                        score = 1.0f
                        note = "Exact normalized wording match preserved from TM bank."
                    }
                    !sameSubject && sharedCount >= 2 && (jaccard >= 0.56f || isSubsetConceptMatch) -> {
                        linkType = QuestionLinkType.CROSS_SUBJECT
                        score = maxOf(jaccard, if (isSubsetConceptMatch) 0.78f else jaccard)
                        note = "Cross-subject overlapping concept."
                    }
                    sameSubject && sharedCount >= 2 && (jaccard >= 0.60f || isSubsetConceptMatch) -> {
                        linkType = QuestionLinkType.OVERLAPPING
                        score = maxOf(jaccard, if (isSubsetConceptMatch) 0.75f else jaccard)
                        note = "Overlapping topic across TM exam questions."
                    }
                    else -> {
                        linkType = null
                        score = 0f
                        note = ""
                    }
                }

                if (linkType != null) {
                    links.add(
                        QuestionLinkEntity(
                            id = "lnk_${qA.id}_${qB.id}",
                            questionId = qA.id,
                            relatedQuestionId = qB.id,
                            linkType = linkType.name,
                            similarityScore = score,
                            note = note
                        )
                    )
                    links.add(
                        QuestionLinkEntity(
                            id = "lnk_${qB.id}_${qA.id}",
                            questionId = qB.id,
                            relatedQuestionId = qA.id,
                            linkType = linkType.name,
                            similarityScore = score,
                            note = note
                        )
                    )
                }
            }
        }

        return links
    }
}
