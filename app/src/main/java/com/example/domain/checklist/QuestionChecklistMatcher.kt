package com.example.domain.checklist

import com.example.domain.model.DailyScheduleTopic

/**
 * Deterministic two-way matcher connecting Daily Schedule topics and the exact 360-question
 * TIMES MEDICO Question Preparation Checklist so completion ticks auto-sync reliably both ways.
 *
 * Matching precedence:
 * 1. Exact 1-to-1 `Checklist ID: <id>` tag embedded when Admin assigns directly from the
 *    Internal Checklist (360 Qs) picker in Daily Schedule.
 * 2. Strict subject-scoped medical keyword matching for topics assigned from the full TM PDF
 *    Question Bank or entered manually. Never matches across different subjects.
 */
object QuestionChecklistMatcher {

    const val CHECKLIST_ID_PREFIX = "Checklist ID: "

    fun formatChecklistTag(questionId: String): String = "$CHECKLIST_ID_PREFIX$questionId"

    fun extractExplicitChecklistId(topic: DailyScheduleTopic): String? {
        for (entry in topic.subtopics) {
            val trimmed = entry.trim()
            if (trimmed.startsWith(CHECKLIST_ID_PREFIX, ignoreCase = true)) {
                val id = trimmed.substring(CHECKLIST_ID_PREFIX.length).trim()
                if (id.isNotBlank()) return id
            }
        }
        return null
    }

    fun resolveChecklistSubjectId(subjectId: String, subjectName: String): String? {
        val combined = "$subjectId $subjectName".lowercase()
        return when {
            "ent" in combined || "oto" in combined || "ear" in combined -> "ent_ear"
            "psm" in combined || "spm" in combined || "community" in combined || "preventive" in combined -> "psm"
            "ophth" in combined || "eye" in combined -> "ophthalmology"
            "fmt" in combined || "forensic" in combined || "toxicology" in combined -> "fmt"
            else -> null
        }
    }

    fun findMatchingChecklistItems(topic: DailyScheduleTopic): List<ChecklistQuestionItem> {
        // 1. Exact 1-to-1 link if assigned from the Checklist Picker
        val explicitId = extractExplicitChecklistId(topic)
        if (explicitId != null) {
            val exact = QuestionChecklistBank.allQuestions.firstOrNull { it.id == explicitId }
            if (exact != null) return listOf(exact)
        }

        // 2. Subject-scoped high-confidence medical keyword match
        val checklistSubjectId = resolveChecklistSubjectId(topic.subjectId, topic.subjectName)
            ?: return emptyList()
        val subjectPool = QuestionChecklistBank.subjects
            .firstOrNull { it.id == checklistSubjectId }
            ?.allQuestions
            .orEmpty()
        if (subjectPool.isEmpty()) return emptyList()

        val topicRawText = buildString {
            append(topic.topicTitle)
            topic.subtopics
                .filterNot { it.startsWith("TM ", ignoreCase = true) || it.startsWith(CHECKLIST_ID_PREFIX, ignoreCase = true) }
                .forEach {
                    append(' ')
                    append(it)
                }
        }

        val topicNorm = normalizeMedicalText(topicRawText)
        val topicTokens = extractCoreMedicalTokens(topicNorm)
        if (topicTokens.isEmpty()) return emptyList()

        val scored = subjectPool.mapNotNull { candidate ->
            val score = computeMatchScore(
                topicNorm = topicNorm,
                topicTokens = topicTokens,
                questionNorm = normalizeMedicalText(candidate.text),
                questionTokens = extractCoreMedicalTokens(normalizeMedicalText(candidate.text))
            )
            if (score >= MATCH_THRESHOLD) candidate to score else null
        }.sortedByDescending { it.second }

        if (scored.isEmpty()) return emptyList()

        // Return the top match, plus any near-tied duplicate (e.g., Acoustic neuroma LAQ + short note)
        val bestScore = scored.first().second
        return scored
            .filter { it.second >= bestScore - 0.08 && it.second >= MATCH_THRESHOLD }
            .take(2)
            .map { it.first }
    }

    fun findMatchingScheduleTopics(
        question: ChecklistQuestionItem,
        topics: List<DailyScheduleTopic>
    ): List<DailyScheduleTopic> {
        if (topics.isEmpty()) return emptyList()

        // 1. Exact explicit links first
        val explicitMatches = topics.filter { extractExplicitChecklistId(it) == question.id }
        if (explicitMatches.isNotEmpty()) return explicitMatches

        // 2. Subject-scoped match where this question is among the topic's matched checklist items
        val questionNorm = normalizeMedicalText(question.text)
        val questionTokens = extractCoreMedicalTokens(questionNorm)
        if (questionTokens.isEmpty()) return emptyList()

        return topics.filter { topic ->
            val topicSubject = resolveChecklistSubjectId(topic.subjectId, topic.subjectName)
            if (topicSubject != question.subjectId) return@filter false

            // If topic has an explicit ID for a DIFFERENT question, never cross-match it
            val explicit = extractExplicitChecklistId(topic)
            if (explicit != null && explicit != question.id) return@filter false

            val topicRawText = buildString {
                append(topic.topicTitle)
                topic.subtopics
                    .filterNot { it.startsWith("TM ", ignoreCase = true) || it.startsWith(CHECKLIST_ID_PREFIX, ignoreCase = true) }
                    .forEach {
                        append(' ')
                        append(it)
                    }
            }
            val topicNorm = normalizeMedicalText(topicRawText)
            val topicTokens = extractCoreMedicalTokens(topicNorm)
            computeMatchScore(topicNorm, topicTokens, questionNorm, questionTokens) >= MATCH_THRESHOLD
        }
    }

    internal fun computeMatchScore(
        topicNorm: String,
        topicTokens: Set<String>,
        questionNorm: String,
        questionTokens: Set<String>
    ): Double {
        if (topicTokens.isEmpty() || questionTokens.isEmpty()) return 0.0

        // Exact normalized text equality
        if (topicNorm == questionNorm) return 1.0

        val intersection = topicTokens.intersect(questionTokens)
        if (intersection.isEmpty()) return 0.0

        val questionCoverage = intersection.size.toDouble() / questionTokens.size.toDouble()
        val topicCoverage = intersection.size.toDouble() / topicTokens.size.toDouble()
        val dice = (2.0 * intersection.size.toDouble()) / (topicTokens.size + questionTokens.size).toDouble()

        // Single-keyword checklist topics (e.g. "Fluorosis.", "Otomycosis", "Presbycusis.", "Bell's palsy.")
        if (questionTokens.size == 1) {
            val solo = questionTokens.first()
            return if (solo.length >= 5 && solo in topicTokens) {
                if (topicTokens.size <= 4) 0.90 else 0.72
            } else {
                0.0
            }
        }

        // Two-keyword checklist topics (e.g. "Bell palsy", "Glue ear", "Carhart notch", "Dying declaration")
        if (questionTokens.size == 2) {
            return when {
                intersection.size == 2 -> if (topicTokens.size <= 6) 0.92 else 0.78
                else -> 0.0
            }
        }

        // Longer topics: require at least 2 overlapping distinct medical terms and strong coverage
        if (intersection.size < 2) return 0.0
        val weighted = (0.55 * dice) + (0.30 * questionCoverage) + (0.15 * topicCoverage)
        return when {
            questionCoverage >= 0.80 && intersection.size >= 2 -> maxOf(weighted, 0.80)
            topicCoverage >= 0.80 && intersection.size >= 2 -> maxOf(weighted, 0.76)
            else -> weighted
        }
    }

    internal fun normalizeMedicalText(raw: String): String {
        var s = raw.lowercase()
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('–', ' ')
            .replace('—', ' ')
            .replace("'s", "")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        // Expand common Indian MBBS abbreviations so TM PDF text & Checklist summary match cleanly
        for ((pattern, replacement) in MEDICAL_ABBREV_EXPANSIONS) {
            s = pattern.replace(s, replacement)
        }
        return s.replace(MULTI_SPACE_REGEX, " ").trim()
    }

    internal fun extractCoreMedicalTokens(normalized: String): Set<String> {
        return normalized.split(' ')
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 3 && it !in BOILERPLATE_STOPWORDS }
            .map { token ->
                // Light plural normalization for medical nouns (e.g., tumours -> tumour, ulcers -> ulcer)
                if (token.length > 5 && token.endsWith("s") && !token.endsWith("ss") && !token.endsWith("is") && !token.endsWith("us")) {
                    token.dropLast(1)
                } else {
                    token
                }
            }
            .toSet()
    }

    private const val MATCH_THRESHOLD = 0.62
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val MEDICAL_ABBREV_EXPANSIONS: List<Pair<Regex, String>> = listOf(
        Regex("\\basom\\b") to "acute suppurative otitis media",
        Regex("\\bcsom\\b") to "chronic suppurative otitis media",
        Regex("\\bcom\\b") to "chronic otitis media",
        Regex("\\btm\\b") to "tympanic membrane",
        Regex("\\bsnhl\\b") to "sensorineural hearing loss",
        Regex("\\bchl\\b") to "conductive hearing loss",
        Regex("\\bbppv\\b") to "benign paroxysmal positional vertigo",
        Regex("\\bpem\\b") to "protein energy malnutrition",
        Regex("\\biud\\b") to "intrauterine device",
        Regex("\\biuds\\b") to "intrauterine device",
        Regex("\\bmtp\\b") to "medical termination pregnancy",
        Regex("\\brct\\b") to "randomized controlled trial",
        Regex("\\bpoag\\b") to "primary open angle glaucoma",
        Regex("\\bpacg\\b") to "primary angle closure glaucoma",
        Regex("\\bmli\\b") to "medicolegal importance",
        Regex("\\bcrpc\\b") to "crpc",
        Regex("\\bipc\\b") to "ipc",
        Regex("\\baetiology\\b") to "etiology",
        Regex("\\baetiopathogenesis\\b") to "etiopathogenesis",
        Regex("\\banaemia\\b") to "anemia",
        Regex("\\bhaemorrhage\\b") to "hemorrhage",
        Regex("\\bhaematoma\\b") to "hematoma",
        Regex("\\boedema\\b") to "edema",
        Regex("\\bmanoeuvre\\b") to "maneuver",
        Regex("\\bcolour\\b") to "color",
        Regex("\\btumour\\b") to "tumor",
        Regex("\\bfibre\\b") to "fiber",
        Regex("\\bimmunisation\\b") to "immunization",
        Regex("\\bpasteurisation\\b") to "pasteurization",
        Regex("\\brandomisation\\b") to "randomization",
        Regex("\\bionising\\b") to "ionizing"
    )

    private val BOILERPLATE_STOPWORDS = setOf(
        "the", "and", "for", "with", "from", "into", "about", "under", "over", "between", "such",
        "define", "definition", "classify", "classification", "describe", "discuss", "write", "short",
        "note", "notes", "detail", "detailed", "explain", "enlist", "enumerate", "mention", "list",
        "brief", "briefly", "add", "what", "how", "why", "its", "their", "any", "two", "three", "four",
        "causes", "cause", "etiology", "etiopathogenesis", "pathogenesis", "pathology", "clinical",
        "features", "feature", "signs", "symptoms", "sign", "symptom", "management", "treatment",
        "investigations", "investigation", "diagnosis", "diagnostic", "differential", "complications",
        "complication", "prevention", "preventive", "control", "measures", "types", "type", "uses",
        "methods", "method", "steps", "step", "advantages", "disadvantages", "merits", "demerits",
        "pros", "cons", "examples", "example", "indications", "significance", "importance", "function",
        "functions", "role", "principles", "factors", "india", "indian", "national", "programme",
        "programmes", "program", "disease", "diseases", "syndrome", "test", "tests", "study", "studies",
        "labelled", "diagram", "read", "textbook", "bank", "not", "your", "also", "asked", "probable",
        "laq", "saq", "vsaq", "each", "vs", "versus", "differences", "difference", "between"
    )
}
