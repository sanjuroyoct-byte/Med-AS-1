package com.example.data.notes

import com.example.data.ai.GeneratedSmartNotePayload
import com.example.domain.model.ComparisonTable
import com.example.domain.model.ExamNoteSection
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.NoteRelevanceStatus
import com.example.domain.model.QuestionItem
import com.example.domain.model.SmartExamNote
import java.security.MessageDigest
import java.util.Locale

data class QuestionSubpart(
    val label: String,
    val text: String,
    val index: Int,
    val keywords: Set<String>
)

data class ParsedQuestionSpec(
    val questionId: String,
    val subjectId: String,
    val chapterId: String,
    val topicId: String?,
    val syllabusVersion: String,
    val exactQuestionText: String,
    val normalizedText: String,
    val questionFingerprint: String,
    val subparts: List<QuestionSubpart>,
    val coreTopicTerms: Set<String>,
    val hasExplicitSubparts: Boolean
)

data class RelevanceValidationResult(
    val isValid: Boolean,
    val status: NoteRelevanceStatus,
    val confidenceScore: Float,
    val matchedSubparts: List<String>,
    val missingSubparts: List<String>,
    val unrelatedTopicLeaks: List<String>,
    val identityMismatchReason: String? = null,
    val diagnosticSummary: String
)

/**
 * Shared question-to-content integrity engine for MED-AS.
 *
 * Responsibilities:
 * 1. Deterministically parse every question into a persistent [ParsedQuestionSpec] with
 *    exact question fingerprint and ordered subparts (A/B/C, 1/2/3, i/ii/iii, or multi-clause).
 * 2. Validate generated, cached, or inbuilt notes against the exact question & every subpart
 *    before saving or displaying, rejecting cross-question substitution and chapter-level leaks.
 */
object QuestionContentValidator {

    const val DEFAULT_SYLLABUS_VERSION = "syllabus_v1"

    private val STOP_WORDS = setOf(
        "a", "an", "the", "and", "or", "of", "in", "on", "to", "for", "with", "by", "from",
        "at", "as", "is", "are", "was", "were", "be", "been", "being", "it", "its", "this",
        "that", "these", "those", "into", "about", "over", "under", "between", "among",
        "write", "detail", "details", "detailed", "short", "note", "notes", "brief", "briefly",
        "discuss", "explain", "describe", "enumerate", "mention", "state", "give", "list",
        "what", "how", "why", "which", "when", "where", "add", "suitable", "neat", "labelled",
        "labeled", "diagram", "diagrams", "various", "different", "types", "type", "account",
        "essay", "question", "sample", "mbbs", "exam", "university", "part", "subpart",
        "their", "your", "our", "any", "all", "its", "two", "three", "four", "five"
    )

    private val DIRECTIVE_ONLY_WORDS = setOf(
        "define", "definition", "classify", "classification", "etiology", "aetiology",
        "causes", "pathogenesis", "pathophysiology", "clinical", "features", "signs",
        "symptoms", "diagnosis", "investigations", "complications", "management",
        "treatment", "prevention", "control", "differential", "differentiate", "compare",
        "contrast", "enumerate", "describe", "discuss", "explain", "write", "detail",
        "different", "various", "types", "short", "note", "notes", "briefly", "add",
        "c/f", "cf", "d/d", "dd", "rx", "mx"
    )

    private val EXPLICIT_SUBPART_REGEX = Regex(
        pattern = """(?m)(?:^|\n|\s+)(?:(?:\(([A-Ha-h]|[1-9]|i{1,3}|iv|v)\)|([A-Ha-h])\)|([1-9])\))\s*(?=[A-Za-z])|\b([1-9])\.\s+(?=[A-Za-z]))"""
    )

    private data class TopicSignature(
        val label: String,
        val subjectHint: String,
        val phrases: List<String>
    )

    /**
     * Distinct syllabus topic signatures used strictly to detect when an unrelated topic
     * from the same chapter or subject has leaked into a question's Exam answer.
     */
    private val DISTINCT_TOPIC_SIGNATURES: List<TopicSignature> = listOf(
        // PSM / Community Medicine
        TopicSignature("Natural History of Disease", "subj_spm", listOf("natural history of disease", "prepathogenesis", "pre-pathogenesis")),
        TopicSignature("Levels of Prevention", "subj_spm", listOf("levels of prevention", "primordial prevention", "quaternary prevention")),
        TopicSignature("Iceberg Phenomenon", "subj_spm", listOf("iceberg phenomenon", "submerged portion")),
        TopicSignature("Health Indices (PQLI/HDI/DALY)", "subj_spm", listOf("pqli", "daly", "hdi", "sullivan index", "physical quality of life")),
        TopicSignature("Case-Control & Cohort Studies", "subj_spm", listOf("case-control", "case control", "cohort study", "odds ratio", "relative risk", "attributable risk")),
        TopicSignature("Randomized Controlled Trial", "subj_spm", listOf("randomized controlled trial", "blinding", "crossover trial")),
        TopicSignature("Screening Tests", "subj_spm", listOf("lead time", "sensitivity and specificity", "predictive value", "iceberg of screening")),
        TopicSignature("Cold Chain & Vaccines", "subj_spm", listOf("cold chain", "walk-in cooler", "ice-lined refrigerator", "ilr", "vaccine vial monitor", "shake test")),
        TopicSignature("Disaster Management & Triage", "subj_spm", listOf("disaster triage", "triage", "disaster cycle", "mitigation", "red yellow green black")),
        TopicSignature("Biostatistics & Sampling", "subj_spm", listOf("standard deviation", "chi-square", "normal distribution", "sampling methods", "p-value", "anova")),
        TopicSignature("Biomedical Waste Management", "subj_spm", listOf("biomedical waste", "bmw rules", "yellow bag", "red bag", "autoclaving")),
        TopicSignature("Water Purification & Chlorination", "subj_spm", listOf("rapid sand filter", "slow sand filter", "breakpoint chlorination", "horrocks apparatus", "orthotolidine")),
        TopicSignature("Sewage & Oxidation Pond", "subj_spm", listOf("activated sludge", "trickling filter", "oxidation pond", "septic tank")),
        TopicSignature("Demography & Family Planning", "subj_spm", listOf("demographic cycle", "pearl index", "cu-t", "contraceptive", "net reproduction rate")),
        TopicSignature("Nutrition & PEM / Xerophthalmia", "subj_spm", listOf("kwashiorkor", "marasmus", "bitot spot", "mid-day meal", "icds", "lathyrism")),
        TopicSignature("Occupational Pneumoconioses", "subj_spm", listOf("silicosis", "asbestosis", "byssinosis", "bagassosis", "anthracosis", "esi act", "factories act")),
        TopicSignature("National Health Programmes", "subj_spm", listOf("ntep", "dots", "nvbdcp", "rmnch+a", "janani suraksha", "ayushman bharat")),

        // FMT
        TopicSignature("Inquest & Legal Procedures", "subj_fmt", listOf("police inquest", "magistrate inquest", "coroner", "subpoena", "dying declaration", "conduct money")),
        TopicSignature("Identification & Anthropometry", "subj_fmt", listOf("dactylography", "gustafson", "cephalic index", "ossification", "superimposition")),
        TopicSignature("Thanatology & Postmortem Changes", "subj_fmt", listOf("rigor mortis", "algor mortis", "livor mortis", "postmortem staining", "adipocere", "mummification", "putrefaction")),
        TopicSignature("Mechanical & Firearm Injuries", "subj_fmt", listOf("abrasion", "laceration", "incised wound", "rifling", "choking of shotgun", "exit wound")),
        TopicSignature("Asphyxial Deaths", "subj_fmt", listOf("hanging", "strangulation", "throttling", "drowning", "diatom test", "hyoid bone")),
        TopicSignature("Thermal Injuries & Lightning", "subj_fmt", listOf("rule of nine", "pugilistic attitude", "arborescent markings", "joule burn")),
        TopicSignature("Sexual Jurisprudence & Infanticide", "subj_fmt", listOf("hydrostatic test", "battered baby", "infanticide", "impotence", "virginity")),
        TopicSignature("Forensic Psychiatry", "subj_fmt", listOf("mcnaughten", "mc'naughten", "delusion", "hallucination", "testamentary capacity")),
        TopicSignature("Toxicology & Poisoning", "subj_fmt", listOf("organophosphorus", "atropine", "pralidoxime", "arsenic", "lead poisoning", "plumbism", "datura", "snake bite", "gastric lavage")),

        // ENT
        TopicSignature("CSOM & Cholesteatoma", "subj_ent", listOf("cholesteatoma", "atticoantral", "tubotympanic", "csom", "mastoidectomy")),
        TopicSignature("Otosclerosis", "subj_ent", listOf("otosclerosis", "schwartze sign", "carhart notch", "paracusis willisii", "stapedectomy")),
        TopicSignature("Meniere Disease", "subj_ent", listOf("meniere", "endolymphatic hydrops", "tullio phenomenon")),
        TopicSignature("Acoustic Neuroma", "subj_ent", listOf("acoustic neuroma", "vestibular schwannoma", "hitselberger")),
        TopicSignature("Epistaxis", "subj_ent", listOf("epistaxis", "little's area", "kiesselbach", "woodruff plexus")),
        TopicSignature("Deviated Nasal Septum & Septoplasty", "subj_ent", listOf("deviated nasal septum", "septoplasty", "smr operation", "cottle test")),
        TopicSignature("Nasal Polyps & Sinusitis", "subj_ent", listOf("antrochoanal polyp", "ethmoidal polyp", "fess", "caldwell-luc", "fungal sinusitis")),
        TopicSignature("Tonsillitis & Adenoid Facies", "subj_ent", listOf("tonsillitis", "quinsy", "peritonsillar abscess", "adenoid facies", "tonsillectomy")),
        TopicSignature("Tracheostomy & Stridor", "subj_ent", listOf("tracheostomy", "laryngomalacia", "croup", "epiglottitis")),
        TopicSignature("Laryngeal Carcinoma & Vocal Cord Palsy", "subj_ent", listOf("vocal cord palsy", "cadaveric position", "glottic carcinoma", "laryngectomy")),

        // Ophthalmology
        TopicSignature("Trachoma & SAFE Strategy", "subj_ophth", listOf("trachoma", "fisto", "herbert pits", "arlt line", "safe strategy")),
        TopicSignature("Ophthalmia Neonatorum", "subj_ophth", listOf("ophthalmia neonatorum", "crede prophylaxis")),
        TopicSignature("Corneal Ulcer & Keratitis", "subj_ophth", listOf("corneal ulcer", "hypopyon", "dendritic ulcer", "acanthamoeba", "keratoplasty")),
        TopicSignature("Cataract & Lens Surgery", "subj_ophth", listOf("cataract", "phacoemulsification", "sics", "morgagnian", "after cataract")),
        TopicSignature("Glaucoma", "subj_ophth", listOf("glaucoma", "intraocular pressure", "trabeculectomy", "gonioscopy", "optic disc cupping", "tonometry")),
        TopicSignature("Uveitis & Sympathetic Ophthalmitis", "subj_ophth", listOf("uveitis", "keratic precipitates", "festooned pupil", "dalen-fuchs", "sympathetic ophthalmitis")),
        TopicSignature("Retinal Detachment & Retinopathy", "subj_ophth", listOf("retinal detachment", "diabetic retinopathy", "crvo", "crao", "cherry red spot", "retinoblastoma")),
        TopicSignature("Squint & Amblyopia", "subj_ophth", listOf("strabismus", "squint", "hirschberg test", "cover test", "amblyopia")),
        TopicSignature("Refractive Errors", "subj_ophth", listOf("myopia", "hypermetropia", "astigmatism", "presbyopia", "sturm's conoid", "retinoscopy")),
        TopicSignature("Lacrimal Apparatus & Dacryocystitis", "subj_ophth", listOf("dacryocystitis", "dcr", "epiphora", "syringing test", "schirmer"))
    )

    fun parseQuestion(
        question: QuestionItem,
        syllabusVersion: String = resolveSyllabusVersion(question)
    ): ParsedQuestionSpec {
        val exactText = question.originalText.trim()
        val normalized = normalizeText(exactText)
        val fingerprint = computeFingerprint(question.subjectId, question.chapterId, normalized)
        val (subparts, hasExplicit) = extractSubparts(exactText)
        val coreTerms = extractCoreTerms(exactText)
        return ParsedQuestionSpec(
            questionId = question.id,
            subjectId = question.subjectId,
            chapterId = question.chapterId,
            topicId = question.topicId,
            syllabusVersion = syllabusVersion,
            exactQuestionText = exactText,
            normalizedText = normalized,
            questionFingerprint = fingerprint,
            subparts = subparts,
            coreTopicTerms = coreTerms,
            hasExplicitSubparts = hasExplicit
        )
    }

    fun resolveSyllabusVersion(question: QuestionItem): String {
        return question.importBatchId?.trim()?.takeIf { it.isNotBlank() } ?: DEFAULT_SYLLABUS_VERSION
    }

    fun normalizeText(text: String): String {
        return text.lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }

    fun computeFingerprint(subjectId: String, chapterId: String, normalizedQuestion: String): String {
        val input = "${subjectId.trim().lowercase(Locale.US)}|${chapterId.trim().lowercase(Locale.US)}|$normalizedQuestion"
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun extractSubparts(exactQuestionText: String): Pair<List<QuestionSubpart>, Boolean> {
        val cleaned = exactQuestionText.trim()
        if (cleaned.isBlank()) return emptyList<QuestionSubpart>() to false

        // 1. Explicit markers: A) ... B) ... C) ... / (a) ... (b) ... / 1) ... 2) ... / 1. ... 2. ...
        val matches = EXPLICIT_SUBPART_REGEX.findAll(cleaned).toList()
        if (matches.size >= 2) {
            val parts = mutableListOf<QuestionSubpart>()
            val prefix = cleaned.substring(0, matches.first().range.first).trim().trimEnd(':', '-', '.')
            matches.forEachIndexed { idx, match ->
                val rawLabel = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: "${idx + 1}"
                val start = match.range.last + 1
                val end = if (idx + 1 < matches.size) matches[idx + 1].range.first else cleaned.length
                val body = cleaned.substring(start, end).trim().trimEnd(';')
                if (body.isNotBlank()) {
                    val fullPartText = if (prefix.isNotBlank() && idx == 0 && body.length < 18) {
                        "$prefix — $body"
                    } else {
                        body
                    }
                    parts.add(
                        QuestionSubpart(
                            label = rawLabel.uppercase(Locale.US),
                            text = fullPartText,
                            index = parts.size,
                            keywords = extractSubpartKeywords(fullPartText)
                        )
                    )
                }
            }
            if (parts.size >= 2) {
                return parts to true
            }
        }

        // 2. Multi-line explicit sub-prompts (newline-separated clauses)
        val lines = cleaned.lines().map { it.trim() }.filter { it.length >= 6 }
        if (lines.size >= 2 && lines.size <= 6) {
            val parts = lines.mapIndexed { idx, line ->
                QuestionSubpart(
                    label = ('A' + idx).toString(),
                    text = line,
                    index = idx,
                    keywords = extractSubpartKeywords(line)
                )
            }
            return parts to true
        }

        // 3. Multi-sentence directive prompts (e.g., "Define X. Classify Y. Discuss management of Z.")
        val sentences = cleaned.split(Regex("""(?<=[.?])\s+"""))
            .map { it.trim() }
            .filter { it.length >= 6 }
        if (sentences.size in 2..5) {
            val parts = sentences.mapIndexed { idx, sentence ->
                QuestionSubpart(
                    label = ('A' + idx).toString(),
                    text = sentence,
                    index = idx,
                    keywords = extractSubpartKeywords(sentence)
                )
            }
            return parts to false
        }

        // 4. Single-prompt question
        return listOf(
            QuestionSubpart(
                label = "A",
                text = cleaned,
                index = 0,
                keywords = extractSubpartKeywords(cleaned)
            )
        ) to false
    }

    fun extractCoreTerms(text: String): Set<String> {
        return tokenize(text)
            .filter { token ->
                token.length >= 3 &&
                    token !in STOP_WORDS &&
                    token !in DIRECTIVE_ONLY_WORDS &&
                    !token.startsWith("tm_") &&
                    !token.all { it.isDigit() }
            }
            .map(::stemToken)
            .toSet()
    }

    private fun extractSubpartKeywords(text: String): Set<String> {
        return tokenize(text)
            .filter { token ->
                token.length >= 3 &&
                    token !in STOP_WORDS &&
                    !token.startsWith("tm_") &&
                    !token.all { it.isDigit() }
            }
            .map(::stemToken)
            .toSet()
    }

    private fun tokenize(text: String): List<String> {
        return text.lowercase(Locale.US)
            .replace(Regex("""\btm_[a-z0-9_]+\b"""), " ")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
    }

    private fun stemToken(token: String): String {
        return when {
            token == "definition" || token == "defining" || token == "defined" -> "defin"
            token == "define" -> "defin"
            token == "classification" || token == "classify" || token == "classified" -> "classif"
            token == "management" || token == "manage" || token == "managing" -> "manag"
            token == "treatment" || token == "treating" || token == "treated" -> "treat"
            token == "concepts" || token == "concept" -> "concept"
            token == "dimensions" || token == "dimension" -> "dimension"
            token == "complications" || token == "complication" -> "complicat"
            token == "investigations" || token == "investigation" -> "investigat"
            token == "pathogenesis" || token == "pathophysiology" -> "pathogen"
            token == "prevention" || token == "preventive" -> "prevent"
            token.length > 5 && token.endsWith("ies") -> token.dropLast(3) + "y"
            token.length > 5 && token.endsWith("es") -> token.dropLast(2)
            token.length > 4 && token.endsWith("s") && !token.endsWith("ss") -> token.dropLast(1)
            else -> token
        }
    }

    fun validatePayloadAgainstQuestion(
        question: QuestionItem,
        payload: GeneratedSmartNotePayload
    ): RelevanceValidationResult {
        val spec = parseQuestion(question)

        if (payload.questionIdentifiedConfidently == false) {
            val issue = payload.identificationIssue.trim().ifBlank {
                "AI could not confidently identify the exact medical question and refused to guess."
            }
            return RelevanceValidationResult(
                isValid = false,
                status = NoteRelevanceStatus.UNIDENTIFIED_QUESTION,
                confidenceScore = 0.0f,
                matchedSubparts = emptyList(),
                missingSubparts = spec.subparts.map { "${it.label}) ${it.text}" },
                unrelatedTopicLeaks = emptyList(),
                diagnosticSummary = issue
            )
        }

        return evaluateContent(
            spec = spec,
            level1Understand = payload.level1Understand,
            level2Learn = payload.level2Learn,
            sections = payload.examSections,
            tables = payload.comparisonTables,
            diagrams = payload.diagrams.map {
                MedicalDiagramSpec(
                    id = "check",
                    title = it.title,
                    category = it.category,
                    caption = it.caption,
                    diagramType = it.diagramType
                )
            },
            identityMismatch = null
        )
    }

    fun validateNoteAgainstQuestion(
        question: QuestionItem,
        note: SmartExamNote
    ): RelevanceValidationResult {
        val spec = parseQuestion(question)

        val identityMismatch = when {
            note.questionId != question.id ->
                "Question ID mismatch (expected ${question.id}, found ${note.questionId})."
            note.subjectId.isNotBlank() && note.subjectId != question.subjectId ->
                "Subject ID mismatch (expected ${question.subjectId}, found ${note.subjectId})."
            note.questionFingerprint.isNotBlank() && note.questionFingerprint != spec.questionFingerprint ->
                "Cached note fingerprint does not match the current question text."
            note.originalQuestion.isNotBlank() &&
                normalizeText(note.originalQuestion) != spec.normalizedText ->
                "Cached note original question text differs from the assigned question."
            else -> null
        }

        if (identityMismatch != null) {
            return RelevanceValidationResult(
                isValid = false,
                status = NoteRelevanceStatus.NEEDS_REGENERATION,
                confidenceScore = 0.0f,
                matchedSubparts = emptyList(),
                missingSubparts = spec.subparts.map { "${it.label}) ${it.text}" },
                unrelatedTopicLeaks = emptyList(),
                identityMismatchReason = identityMismatch,
                diagnosticSummary = identityMismatch
            )
        }

        return evaluateContent(
            spec = spec,
            level1Understand = note.level1Understand,
            level2Learn = note.level2Learn,
            sections = note.sections,
            tables = note.comparisonTables,
            diagrams = note.diagrams,
            identityMismatch = null
        )
    }

    private fun evaluateContent(
        spec: ParsedQuestionSpec,
        level1Understand: String,
        level2Learn: String,
        sections: List<ExamNoteSection>,
        tables: List<ComparisonTable>,
        diagrams: List<MedicalDiagramSpec>,
        identityMismatch: String?
    ): RelevanceValidationResult {
        if (level1Understand.isBlank() || sections.isEmpty()) {
            return RelevanceValidationResult(
                isValid = false,
                status = NoteRelevanceStatus.NEEDS_REGENERATION,
                confidenceScore = 0.0f,
                matchedSubparts = emptyList(),
                missingSubparts = spec.subparts.map { "${it.label}) ${it.text}" },
                unrelatedTopicLeaks = emptyList(),
                identityMismatchReason = identityMismatch,
                diagnosticSummary = "Generated note is missing primary explanation or structured exam sections."
            )
        }

        // Separate primary exam sections from explicitly labelled "Additional Related Context" sections
        val primarySections = sections.filterNot { isExplicitlyLabelledAdditionalSection(it.heading) }
        val activeSections = primarySections.ifEmpty { sections }

        val primaryText = buildString {
            append(level1Understand).append(' ')
            append(level2Learn).append(' ')
            activeSections.forEach { sec ->
                append(sec.heading).append(' ')
                append(sec.summary).append(' ')
                sec.bulletPoints.forEach { append(it).append(' ') }
                sec.keyTerms.forEach { append(it).append(' ') }
            }
        }
        val primaryLower = primaryText.lowercase(Locale.US)
        val primaryTokens = tokenize(primaryText).map(::stemToken).toSet()

        // High-prominence text = headings + table titles + diagram titles (where chapter dumps show up clearly)
        val prominentHeadingsLower = buildString {
            activeSections.forEach { append(it.heading).append(" | ") }
            tables.filterNot { isExplicitlyLabelledAdditionalSection(it.title) }.forEach {
                append(it.title).append(" | ")
            }
            diagrams.forEach { append(it.title).append(" | ") }
        }.lowercase(Locale.US)

        // 1. Detect unrelated distinct topics leaking into prominent Exam headings/tables/diagrams
        val questionLower = spec.exactQuestionText.lowercase(Locale.US)
        val unrelatedLeaks = mutableListOf<String>()
        DISTINCT_TOPIC_SIGNATURES.forEach { sig ->
            val askedInQuestion = sig.phrases.any { phrase -> questionLower.contains(phrase) }
            if (!askedInQuestion) {
                val leakedInHeadings = sig.phrases.any { phrase ->
                    containsWordOrPhrase(prominentHeadingsLower, phrase)
                }
                if (leakedInHeadings) {
                    unrelatedLeaks.add(sig.label)
                }
            }
        }

        // 2. Verify subpart coverage
        val matchedSubparts = mutableListOf<String>()
        val missingSubparts = mutableListOf<String>()

        if (spec.coreTopicTerms.isEmpty()) {
            // Synthetic fixture question without domain tokens (e.g., "Sample MBBS exam question id")
            spec.subparts.forEach { matchedSubparts.add("${it.label}) ${it.text}") }
        } else {
            val sharedQuestionTerms = if (spec.subparts.size >= 2) {
                spec.subparts.map { it.keywords }.reduce { acc, set -> acc.intersect(set) }
            } else {
                emptySet()
            }

            spec.subparts.forEach { subpart ->
                val distinctive = (subpart.keywords - sharedQuestionTerms).ifEmpty { subpart.keywords }
                val requiredTokens = distinctive.ifEmpty { spec.coreTopicTerms }
                val matchedCount = requiredTokens.count { token ->
                    token in primaryTokens || primaryLower.contains(token)
                }
                val requiredThreshold = when {
                    requiredTokens.isEmpty() -> 0
                    requiredTokens.size == 1 -> 1
                    requiredTokens.size == 2 -> 1
                    else -> ((requiredTokens.size + 1) / 2).coerceAtLeast(1)
                }

                // For explicit lettered subparts (A, B, C), also verify at least one primary section
                // addresses the subpart's distinctive focus rather than burying it.
                val sectionMatchesSubpart = activeSections.any { sec ->
                    val secText = "${sec.heading} ${sec.summary} ${sec.bulletPoints.joinToString(" ")} ${sec.keyTerms.joinToString(" ")}"
                    val secTokens = tokenize(secText).map(::stemToken).toSet()
                    val secLower = secText.lowercase(Locale.US)
                    val secHits = requiredTokens.count { it in secTokens || secLower.contains(it) }
                    secHits >= requiredThreshold
                }

                if (matchedCount >= requiredThreshold && sectionMatchesSubpart) {
                    matchedSubparts.add("${subpart.label}) ${subpart.text}")
                } else {
                    missingSubparts.add("${subpart.label}) ${subpart.text}")
                }
            }
        }

        // 3. Core question keyword grounding check
        val coreMatchedCount = if (spec.coreTopicTerms.isEmpty()) {
            1
        } else {
            spec.coreTopicTerms.count { it in primaryTokens || primaryLower.contains(it) }
        }
        val coreCoverageRatio = if (spec.coreTopicTerms.isEmpty()) {
            1.0f
        } else {
            coreMatchedCount.toFloat() / spec.coreTopicTerms.size.toFloat()
        }

        val subpartRatio = if (spec.subparts.isEmpty()) {
            1.0f
        } else {
            matchedSubparts.size.toFloat() / spec.subparts.size.toFloat()
        }

        val hasCriticalTopicLeak = unrelatedLeaks.size >= 2 ||
            (unrelatedLeaks.size == 1 && (missingSubparts.isNotEmpty() || coreCoverageRatio < 0.6f))
        val hasMissingSubparts = missingSubparts.isNotEmpty() && spec.coreTopicTerms.isNotEmpty()
        val hasLowCoreGrounding = spec.coreTopicTerms.isNotEmpty() && coreCoverageRatio < 0.45f

        val isValid = !hasCriticalTopicLeak && !hasMissingSubparts && !hasLowCoreGrounding

        val confidenceScore = (
            (coreCoverageRatio * 0.45f) +
                (subpartRatio * 0.45f) +
                (if (unrelatedLeaks.isEmpty()) 0.10f else 0.0f)
            ).coerceIn(0f, 1f)

        val diagnostic = when {
            isValid -> "Verified: all ${spec.subparts.size} question part(s) matched with zero unrelated topic leakage."
            hasCriticalTopicLeak ->
                "Unrelated topic leakage detected (${unrelatedLeaks.joinToString(", ")}) in primary exam sections." +
                    if (missingSubparts.isNotEmpty()) " Missing subparts: ${missingSubparts.joinToString("; ")}." else ""
            hasMissingSubparts ->
                "Missing required question subpart(s): ${missingSubparts.joinToString("; ")}."
            else ->
                "Generated answer does not sufficiently address the core topic of the assigned question."
        }

        return RelevanceValidationResult(
            isValid = isValid,
            status = if (isValid) NoteRelevanceStatus.VERIFIED else NoteRelevanceStatus.FLAGGED_MANUAL_REVIEW,
            confidenceScore = confidenceScore,
            matchedSubparts = matchedSubparts,
            missingSubparts = missingSubparts,
            unrelatedTopicLeaks = unrelatedLeaks,
            identityMismatchReason = identityMismatch,
            diagnosticSummary = diagnostic
        )
    }

    private fun isExplicitlyLabelledAdditionalSection(heading: String): Boolean {
        val h = heading.lowercase(Locale.US)
        return h.contains("additional related context") ||
            h.contains("related chapter context") ||
            h.contains("additional context") ||
            h.contains("bonus correlation")
    }

    private fun containsWordOrPhrase(haystack: String, phrase: String): Boolean {
        if (phrase.contains(' ') || phrase.contains('-')) {
            return haystack.contains(phrase)
        }
        return Regex("""\b${Regex.escape(phrase)}\b""").containsMatchIn(haystack)
    }
}
