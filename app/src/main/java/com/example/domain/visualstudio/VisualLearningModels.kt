package com.example.domain.visualstudio

import kotlinx.serialization.Serializable

@Serializable
enum class VisualSubjectTrack(
    val subjectId: String,
    val shortLabel: String,
    val fullTitle: String,
    val textbookRef: String
) {
    ENT(
        subjectId = "subj_ent",
        shortLabel = "ENT",
        fullTitle = "Otorhinolaryngology (ENT)",
        textbookRef = "P.L. Dhingra & Shruti Dhingra — Diseases of Ear, Nose and Throat"
    ),
    OPHTHALMOLOGY(
        subjectId = "subj_ophth",
        shortLabel = "Ophthalmology",
        fullTitle = "Ophthalmology",
        textbookRef = "A.K. Khurana — Comprehensive Ophthalmology"
    ),
    PSM(
        subjectId = "subj_psm",
        shortLabel = "PSM",
        fullTitle = "Community Medicine / PSM",
        textbookRef = "Park's Textbook of Preventive and Social Medicine (28th Ed.)"
    ),
    FMT(
        subjectId = "subj_fmt_y3",
        shortLabel = "FMT",
        fullTitle = "Forensic Medicine & Toxicology",
        textbookRef = "K.S. Narayan Reddy / Rajesh Bardale — Forensic Medicine & Toxicology"
    );

    companion object {
        fun fromSubjectIdOrName(subjectId: String, subjectName: String): VisualSubjectTrack? {
            val idLower = subjectId.lowercase()
            val nameLower = subjectName.lowercase()
            return when {
                idLower.contains("ent") || nameLower.contains("ent") || nameLower.contains("otorhino") -> ENT
                idLower.contains("ophth") || nameLower.contains("ophth") -> OPHTHALMOLOGY
                idLower.contains("psm") || idLower.contains("spm") || nameLower.contains("psm") || nameLower.contains("community") -> PSM
                idLower.contains("fmt") || nameLower.contains("fmt") || nameLower.contains("forensic") -> FMT
                else -> null
            }
        }
    }
}

@Serializable
enum class VisualWorkflowStatus(val label: String) {
    AI_DRAFT("AI Draft"),
    NEEDS_REVIEW("Needs Admin Review"),
    APPROVED_PUBLISHED("Approved & Published"),
    WITHDRAWN("Withdrawn");

    companion object {
        fun fromRaw(raw: String?): VisualWorkflowStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: AI_DRAFT
    }
}

@Serializable
enum class VisualDiagramSource(val label: String) {
    CURATED_VERIFIED("Curated Verified Schematic"),
    ADMIN_UPLOADED("Admin Verified Upload"),
    AI_GENERATED_UNVERIFIED("AI Schematic — Pending Admin Review");

    companion object {
        fun fromRaw(raw: String?): VisualDiagramSource =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: AI_GENERATED_UNVERIFIED
    }
}

@Serializable
data class VisualTermExplanation(
    val term: String = "",
    val simpleMeaning: String = ""
)

@Serializable
data class VisualDiagramLabel(
    val marker: String = "",
    val label: String = "",
    val explanation: String = ""
)

@Serializable
data class VisualDiagramAsset(
    val id: String = "",
    val title: String = "",
    val caption: String = "",
    val diagramType: String = "ANATOMY_SCHEMATIC", // ANATOMY_SCHEMATIC, CLASSIFICATION, PATHWAY, CLINICAL_SIGN
    val svgContent: String = "",
    val uploadedImageUrl: String = "",
    val localImagePath: String = "",
    val storagePath: String = "",
    val labels: List<VisualDiagramLabel> = emptyList(),
    val source: VisualDiagramSource = VisualDiagramSource.AI_GENERATED_UNVERIFIED,
    val isVerified: Boolean = false,
    val flaggedForReview: Boolean = true,
    val reviewNote: String = ""
)

@Serializable
data class VisualFlowStep(
    val id: String = "",
    val title: String = "",
    val detail: String = "",
    val badge: String = "", // e.g., "Trigger", "Mechanism", "First-Line", "Red Flag"
    val branchLabel: String = ""
)

@Serializable
data class VisualFlowchart(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val steps: List<VisualFlowStep> = emptyList(),
    val customSvg: String = ""
)

@Serializable
data class VisualComparisonTable(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val takeawayNote: String = ""
)

@Serializable
data class VisualMnemonic(
    val title: String = "",
    val code: String = "",
    val expansion: String = ""
)

@Serializable
data class VisualMemoryBooster(
    val mnemonics: List<VisualMnemonic> = emptyList(),
    val memoryHooks: List<String> = emptyList(),
    val examKeywords: List<String> = emptyList()
)

@Serializable
data class VisualClinicalExample(
    val title: String = "",
    val vignette: String = "",
    val bedsideClue: String = "",
    val clinicalAction: String = ""
)

@Serializable
data class VisualExamAnswers(
    val exactQuestionPrompt: String = "",
    val twoMarkAnswer: String = "",
    val fiveMarkAnswer: String = "",
    val tenMarkAnswer: String = "",
    val examinerTip: String = ""
)

@Serializable
data class VisualFlashcard(
    val id: String = "",
    val front: String = "",
    val back: String = "",
    val tag: String = ""
)

@Serializable
data class VisualRecallQuestion(
    val id: String = "",
    val question: String = "",
    val answer: String = "",
    val hint: String = ""
)

@Serializable
data class VisualStudioTopicPackage(
    val packageId: String,
    val subjectId: String,
    val subjectName: String,
    val chapterId: String,
    val chapterTitle: String,
    val topicId: String,
    val topicTitle: String,
    val linkedQuestionId: String = "",
    val linkedQuestionText: String = "",
    // Section 1: Easy Explanation
    val easyExplanationSummary: String = "",
    val keyConcepts: List<String> = emptyList(),
    val difficultTerms: List<VisualTermExplanation> = emptyList(),
    // Section 2: Visual Diagrams
    val diagrams: List<VisualDiagramAsset> = emptyList(),
    // Section 3: Flowcharts
    val flowcharts: List<VisualFlowchart> = emptyList(),
    // Section 4: Classification Tables
    val classificationTables: List<VisualComparisonTable> = emptyList(),
    // Section 5: Memory Booster
    val memoryBooster: VisualMemoryBooster = VisualMemoryBooster(),
    // Section 6: Clinical Connection
    val clinicalSummary: String = "",
    val clinicalExamples: List<VisualClinicalExample> = emptyList(),
    // Section 7: Exam Answer (2M / 5M / 10M)
    val examAnswers: VisualExamAnswers = VisualExamAnswers(),
    // Section 8: Active Recall
    val flashcards: List<VisualFlashcard> = emptyList(),
    val recallQuestions: List<VisualRecallQuestion> = emptyList(),
    // Metadata, Governance & Verification
    val textbookReference: String = "",
    val workflowStatus: VisualWorkflowStatus = VisualWorkflowStatus.NEEDS_REVIEW,
    val hasUnverifiedDiagrams: Boolean = false,
    val isCuratedSeed: Boolean = false,
    val adminReviewerNote: String = "",
    val createdByUid: String = "",
    val approvedByUid: String = "",
    val versionNumber: Int = 1,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class VisualStudioProgress(
    val packageId: String,
    val studentUid: String,
    val masteredFlashcardIds: Set<String> = emptySet(),
    val completedRecallQuestionIds: Set<String> = emptySet(),
    val isTopicCompleted: Boolean = false,
    val lastStudiedAtEpochMs: Long = 0L
)

data class VisualSyllabusTopicOption(
    val topicKey: String,
    val subjectId: String,
    val subjectName: String,
    val chapterId: String,
    val chapterTitle: String,
    val topicId: String,
    val topicTitle: String,
    val sampleQuestionId: String = "",
    val sampleQuestionText: String = "",
    val isHighYield: Boolean = false
)
