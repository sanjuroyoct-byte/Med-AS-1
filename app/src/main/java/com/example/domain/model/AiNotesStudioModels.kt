package com.example.domain.model

import kotlinx.serialization.Serializable

enum class NotesUploadSourceType(val label: String) {
    HANDWRITTEN_NOTES("Handwritten Notes"),
    PRINTED_NOTES("Printed Notes"),
    IMAGE_SET("Multi-Page Images"),
    PDF_DOCUMENT("PDF Document");

    companion object {
        fun fromRaw(raw: String?): NotesUploadSourceType =
            entries.firstOrNull { it.name == raw } ?: HANDWRITTEN_NOTES
    }
}

enum class NotesStudioWorkflowStatus(val label: String) {
    UPLOADED("Uploaded (Unprocessed)"),
    OCR_EXTRACTED("OCR Extracted (Verify)"),
    AI_DRAFT_READY("AI Draft (Pending Approval)"),
    APPROVED_PUBLISHED("Approved & Published"),
    WITHDRAWN("Withdrawn");

    companion object {
        fun fromRaw(raw: String?): NotesStudioWorkflowStatus =
            entries.firstOrNull { it.name == raw } ?: UPLOADED
    }
}

enum class ExamMarkPattern(val marks: Int, val label: String, val guidance: String) {
    MARKS_2(2, "2 Marks", "Very Short Answer: crisp definition + 2–3 high-yield points"),
    MARKS_5(5, "5 Marks", "Short Note: definition, classification/key mechanism, clinical features & management highlights"),
    MARKS_10(10, "10 Marks", "Structured Essay: complete headings, neat labelled diagram/table & management"),
    MARKS_15(15, "15 Marks", "Long University Essay: exhaustive clinical correlation, etiopathogenesis, investigations, treatment & complications");

    companion object {
        fun fromMarks(marks: Int): ExamMarkPattern =
            entries.firstOrNull { it.marks == marks } ?: MARKS_5
    }
}

enum class AiFlashcardCategory(val label: String) {
    QA_CARD("Q & A"),
    DEFINITION_CLASSIFICATION("Definition & Classification"),
    FACTS_DIFFERENCES("Facts & Differences"),
    CLINICAL_CASE("Clinical Case"),
    INVESTIGATION_DIAGNOSIS("Investigation & Diagnosis"),
    HIGH_YIELD_EXAM("High-Yield Exam");

    companion object {
        fun fromRaw(raw: String?): AiFlashcardCategory =
            entries.firstOrNull { it.name == raw } ?: QA_CARD
    }
}

enum class FlashcardRecallAction(val label: String) {
    DONT_KNOW("Don't Know"),
    HARD("Needs Review"),
    KNOW("Know")
}

@Serializable
data class NotePageAsset(
    val pageId: String,
    val pageOrder: Int,
    val fileName: String,
    val mimeType: String,
    val localFilePath: String,
    val storagePath: String = "",
    val downloadUrl: String = "",
    val fileSizeBytes: Long = 0L,
    val sha256Checksum: String = "",
    val pageCountInFile: Int = 1,
    val uploadedAtEpochMs: Long = 0L
)

@Serializable
data class OcrTableBlock(
    val title: String,
    val pageNumber: Int = 1,
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList()
)

@Serializable
data class OcrDiagramCallout(
    val diagramTitle: String,
    val pageNumber: Int = 1,
    val labels: List<String> = emptyList(),
    val explanation: String = "",
    val needsManualReview: Boolean = false
)

@Serializable
data class OcrUnclearSection(
    val pageNumber: Int = 1,
    val locationHint: String = "",
    val rawSnippet: String = "",
    val reason: String = "Unclear handwriting or low contrast"
)

@Serializable
data class OcrExtractionPayload(
    val extractedFullText: String = "",
    val recognizedHeadings: List<String> = emptyList(),
    val recognizedFormulas: List<String> = emptyList(),
    val medicalTerminology: List<String> = emptyList(),
    val extractedTables: List<OcrTableBlock> = emptyList(),
    val extractedDiagrams: List<OcrDiagramCallout> = emptyList(),
    val unclearSections: List<OcrUnclearSection> = emptyList(),
    val qualityWarnings: List<String> = emptyList(),
    val isVerifiedByAdmin: Boolean = false,
    val verifiedByAdminUid: String? = null,
    val verifiedAtEpochMs: Long? = null,
    val adminVerificationNote: String = ""
)

@Serializable
data class StructuredNoteSection(
    val sectionKey: String,
    val title: String,
    val uploadedSourcePoints: List<String> = emptyList(),
    val supplementaryAiExplanations: List<String> = emptyList(),
    val sourcePageRefs: List<Int> = emptyList(),
    val clinicalCorrelation: String = "",
    val flaggedForManualReview: Boolean = false,
    val reviewFlagReason: String = ""
)

@Serializable
data class MarkWiseExamAnswer(
    val marks: Int,
    val questionPrompt: String,
    val openingStatement: String,
    val uploadedSourcePoints: List<String> = emptyList(),
    val supplementaryExamPoints: List<String> = emptyList(),
    val diagramOrTableHint: String = "",
    val keyTermsToUnderline: List<String> = emptyList(),
    val sourcePageRefs: List<Int> = emptyList()
)

@Serializable
data class ActiveRecallPrompt(
    val id: String,
    val question: String,
    val expectedKeyPoints: List<String> = emptyList(),
    val sourcePageRef: Int? = null
)

@Serializable
data class ExamOrientedNotesBundle(
    val topicSummary: String = "",
    val sections: List<StructuredNoteSection> = emptyList(),
    val markWiseAnswers: List<MarkWiseExamAnswer> = emptyList(),
    val importantTables: List<OcrTableBlock> = emptyList(),
    val importantDiagrams: List<OcrDiagramCallout> = emptyList(),
    val activeRecallQuestions: List<ActiveRecallPrompt> = emptyList(),
    val medicallyQuestionableFlags: List<String> = emptyList(),
    val sourceFidelityStatement: String = "Uploaded-source points are directly traced to admin-verified pages; supplementary AI explanations are clearly separated and require faculty approval.",
    val generatedAtEpochMs: Long = 0L,
    val modelUsed: String = "gemini-4-hydrogen"
)

data class StudyMaterialVersionRecord(
    val versionId: String,
    val packageId: String,
    val versionNumber: Int,
    val action: String,
    val actorUid: String,
    val actorName: String,
    val summary: String,
    val timestampEpochMs: Long
)

data class StudioFlashcard(
    val cardId: String,
    val packageId: String,
    val linkedScheduleTopicId: String?,
    val subjectId: String,
    val subjectName: String,
    val chapterTitle: String,
    val topicTitle: String,
    val category: AiFlashcardCategory,
    val frontQuestion: String,
    val backAnswer: String,
    val sourcePageRef: Int?,
    val uploadedSourceBasis: String,
    val isAiSupplementary: Boolean,
    val isPublished: Boolean,
    val isDifficult: Boolean,
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Float,
    val lapseCount: Int,
    val nextReviewAtEpochMs: Long,
    val lastReviewedAtEpochMs: Long?,
    val createdAtEpochMs: Long
)

data class StudyMaterialPackage(
    val packageId: String,
    val mbbsYearId: String,
    val mbbsYearLabel: String,
    val subjectId: String,
    val subjectName: String,
    val unitTitle: String,
    val chapterTitle: String,
    val topicTitle: String,
    val subtopicTitle: String,
    val linkedScheduleTopicId: String?,
    val linkedSyllabusTopicId: String?,
    val sourceType: NotesUploadSourceType,
    val workflowStatus: NotesStudioWorkflowStatus,
    val versionNumber: Int,
    val pages: List<NotePageAsset>,
    val ocrExtraction: OcrExtractionPayload?,
    val examNotes: ExamOrientedNotesBundle?,
    val configuredMarkPatterns: List<Int>,
    val storageNotice: String,
    val createdByAdminUid: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val approvedByAdminUid: String?,
    val approvedAtEpochMs: Long?,
    val publishedAtEpochMs: Long?,
    val withdrawnAtEpochMs: Long?,
    val withdrawnReason: String,
    val flashcardCount: Int = 0
)

data class StudentTopicMaterialProgress(
    val progressId: String,
    val studentUid: String,
    val packageId: String,
    val scheduleTopicId: String?,
    val notesRevised: Boolean,
    val originalNotesViewed: Boolean,
    val markWisePracticedCount: Int,
    val recallQuestionsAnswered: Int,
    val flashcardsReviewedCount: Int,
    val revisionCount: Int,
    val lastStudiedAtEpochMs: Long
)

data class AiNotesStudioCostAndLimitsInfo(
    val primaryModel: String = "gemini-4-hydrogen (Free Tier)",
    val fallbackModel: String = "gemini-3.1-flash-lite (Free Tier)",
    val paidServicesActivated: Boolean = false,
    val maxPagesPerUpload: Int = 12,
    val maxFileSizeMb: Int = 15,
    val maxImageDimensionPx: Int = 1600,
    val storageModeSummary: String = "Local encrypted app storage + optional Firebase Storage sync when enabled (no paid billing required)."
)
