package com.example.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light Paper"),
    DARK("Night Study")
}

enum class ExamMarksOption(val marks: Int, val label: String, val formatLabel: String) {
    TWO(2, "2 Marks", "Concise Definition / Key Fact"),
    THREE(3, "3 Marks", "Short Structured Answer"),
    FIVE(5, "5 Marks", "Complete SAQ"),
    TEN(10, "10 Marks", "Detailed LAQ"),
    FIFTEEN(15, "15 Marks", "Comprehensive Essay LAQ")
}

enum class ExplanationLevel(val level: Int, val title: String, val subtitle: String) {
    UNDERSTAND(1, "Level 1: Understand", "Simple English & clear medical terminology"),
    LEARN(2, "Level 2: Learn", "Mechanisms, classifications & correlations"),
    WRITE_IN_EXAM(3, "Level 3: Write in Exam", "Polished headings, subheadings & diagrams")
}

enum class QuestionSourceType(val label: String) {
    TM_ORIGINAL("TM Original"),
    ADDITIONAL_SYLLABUS("Additional Syllabus-Based")
}

enum class QuestionFormatType(val label: String) {
    LAQ("LAQ"),
    SAQ_VSAQ("SAQ / VSAQ"),
    VSAQ("VSAQ")
}

enum class AnswerStatus(val label: String) {
    PENDING("Missing Answer"),
    AWAITING_VERIFICATION("Awaiting Verification"),
    COMPLETED("Completed")
}

enum class QuestionLinkType(val label: String) {
    EXACT_DUPLICATE("Exact Duplicate"),
    OVERLAPPING("Overlapping Concept"),
    CROSS_SUBJECT("Cross-Subject Link")
}

enum class NoteGenerationStatus(val label: String) {
    NOT_GENERATED("Not Generated"),
    BASIC_PREPARED("Basic Prepared (Completing...)"),
    AI_GENERATING("Generating in Background"),
    READY_COMPLETE("Complete & Cached"),
    FAILED("Update Failed")
}

enum class NoteRelevanceStatus(val label: String) {
    VERIFIED("Verified Question Match"),
    OFFLINE_BLUEPRINT("Question Blueprint (Generate AI Answer)"),
    NEEDS_REGENERATION("Needs Regeneration"),
    FLAGGED_MANUAL_REVIEW("Flagged for Manual Review"),
    UNIDENTIFIED_QUESTION("Question Unidentified by AI")
}

enum class PrepPriorityTier(val rank: Int, val label: String) {
    ASRAM_FIRST_INTERNAL(1, "ASRAM 1st Internal"),
    HIGH_YIELD_TM(2, "High-Yield TM (5★+)"),
    OTHER_TM(3, "Other TM Questions"),
    ADDITIONAL_SYLLABUS(4, "Additional Syllabus")
}

enum class PrepQueueStatus(val label: String) {
    QUEUED("Queued"),
    IN_PROGRESS("Generating"),
    COMPLETED("Ready"),
    FAILED("Retry Needed")
}

data class AcademicYear(
    val id: String,
    val title: String,
    val shortLabel: String,
    val orderIndex: Int,
    val isTmPrioritized: Boolean,
    val description: String
)

data class Subject(
    val id: String,
    val yearId: String,
    val name: String,
    val shortCode: String,
    val description: String,
    val isTmSupported: Boolean,
    val isCustom: Boolean,
    val orderIndex: Int,
    val chapterCount: Int = 0,
    val topicCount: Int = 0,
    val questionCount: Int = 0,
    val completedCount: Int = 0,
    val highYieldCount: Int = 0
)

data class Chapter(
    val id: String,
    val subjectId: String,
    val title: String,
    val orderIndex: Int,
    val isCustom: Boolean,
    val topicCount: Int = 0,
    val questionCount: Int = 0,
    val completedCount: Int = 0,
    val highYieldCount: Int = 0
)

data class Topic(
    val id: String,
    val chapterId: String,
    val title: String,
    val orderIndex: Int,
    val isHighYieldFocus: Boolean = false
)

data class QuestionItem(
    val id: String,
    val subjectId: String,
    val chapterId: String,
    val topicId: String? = null,
    val importBatchId: String? = null,
    val sourceType: QuestionSourceType,
    val originalText: String,
    val questionType: QuestionFormatType,
    val starCount: Int,
    val originalStarMark: String,
    val importanceLabel: String,
    val marksHint: String? = null,
    val remarks: String? = null,
    val categoryTags: List<String> = emptyList(),
    val sourcePage: Int = 0,
    val orderIndex: Int = 0,
    val answerStatus: AnswerStatus = AnswerStatus.PENDING,
    val isBookmarked: Boolean = false,
    val linkedCount: Int = 0,
    val isAsramFirstInternal: Boolean = false,
    val hasCachedNote: Boolean = false
)

data class LinkedQuestionDetail(
    val linkId: String,
    val linkType: QuestionLinkType,
    val similarityScore: Float,
    val note: String,
    val relatedQuestion: QuestionItem,
    val relatedChapterTitle: String,
    val relatedSubjectName: String
)

data class TmImportBatch(
    val id: String,
    val subjectId: String,
    val sourceTitle: String,
    val edition: String,
    val totalQuestionsParsed: Int,
    val importedAtEpochMs: Long,
    val isBundledOfficial: Boolean
)

data class SubjectCoverageStat(
    val subject: Subject,
    val totalTmQuestions: Int,
    val laqCount: Int,
    val saqVsaqCount: Int,
    val highYieldCount: Int,
    val completedAnswers: Int,
    val pendingAnswers: Int,
    val awaitingVerificationCount: Int,
    val additionalSyllabusCount: Int
)

data class StudentPreferences(
    val onboardingCompleted: Boolean = false,
    val studentName: String = "",
    val universityName: String = "",
    val activeYearId: String = "year_3",
    val dailyTargetHours: Int = 4,
    val defaultMarks: ExamMarksOption = ExamMarksOption.FIVE,
    val preferredLevel: ExplanationLevel = ExplanationLevel.LEARN,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val examCountdownLabel: String = ""
)

data class CoverageOverview(
    val totalImportedQuestions: Int = 0,
    val completedAnswers: Int = 0,
    val pendingAnswers: Int = 0,
    val awaitingVerificationCount: Int = 0,
    val highYieldTotal: Int = 0,
    val highYieldCompleted: Int = 0,
    val additionalSyllabusCount: Int = 0,
    val duplicateLinksCount: Int = 0,
    val totalChapters: Int = 0,
    val totalTopics: Int = 0,
    val importedBatchesCount: Int = 0
)

data class NotePrepQueueSummary(
    val totalCount: Int = 0,
    val queuedCount: Int = 0,
    val inProgressCount: Int = 0,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val tier1AsramPending: Int = 0,
    val tier2HighYieldPending: Int = 0,
    val tier3OtherTmPending: Int = 0,
    val tier4AdditionalPending: Int = 0
)

data class BackgroundPrepProgress(
    val activeNoteKeys: Set<String> = emptySet(),
    val isBatchRunning: Boolean = false,
    val currentBatchLabel: String? = null,
    val lastBatchMessage: String? = null,
    val lastBatchIsError: Boolean = false
)

@kotlinx.serialization.Serializable
data class ExamNoteSection(
    val heading: String,
    val summary: String = "",
    val bulletPoints: List<String> = emptyList(),
    val keyTerms: List<String> = emptyList()
)

@kotlinx.serialization.Serializable
data class ComparisonTable(
    val title: String,
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList()
)

@kotlinx.serialization.Serializable
data class FlowchartStep(
    val label: String,
    val detail: String = "",
    val role: String = "CLINICAL"
)

@kotlinx.serialization.Serializable
data class FlowchartBlock(
    val title: String,
    val steps: List<FlowchartStep> = emptyList()
)

@kotlinx.serialization.Serializable
data class DiagramNodeSpec(
    val id: String,
    val label: String,
    val sublabel: String = "",
    val groupOrLayer: String = "",
    val role: String = "ANATOMY"
)

@kotlinx.serialization.Serializable
data class DiagramEdgeSpec(
    val fromId: String,
    val toId: String,
    val arrowLabel: String = ""
)

@kotlinx.serialization.Serializable
data class MedicalDiagramSpec(
    val id: String,
    val title: String,
    val category: String,
    val caption: String,
    val diagramType: String,
    val nodes: List<DiagramNodeSpec> = emptyList(),
    val edges: List<DiagramEdgeSpec> = emptyList(),
    val legendItems: List<String> = emptyList(),
    val localImagePath: String? = null
)

data class SmartExamNote(
    val id: String,
    val questionId: String,
    val marks: Int,
    val level1Understand: String,
    val level2Learn: String,
    val sections: List<ExamNoteSection>,
    val comparisonTables: List<ComparisonTable>,
    val flowchart: FlowchartBlock?,
    val diagrams: List<MedicalDiagramSpec>,
    val vivaPearls: List<String>,
    val isVerified: Boolean,
    val generatedAtEpochMs: Long,
    val originalQuestion: String = "",
    val subjectName: String = "",
    val chapterTitle: String = "",
    val contentVersion: Int = 1,
    val generationStatus: NoteGenerationStatus = NoteGenerationStatus.READY_COMPLETE,
    val lastError: String? = null,
    val hasVerifiedBackup: Boolean = false,
    val subjectId: String = "",
    val syllabusVersion: String = "syllabus_v1",
    val questionFingerprint: String = "",
    val relevanceStatus: NoteRelevanceStatus = NoteRelevanceStatus.VERIFIED,
    val validationNote: String? = null
)

enum class StudyPlanPeriod(val label: String) {
    DAILY("Daily Plan"),
    WEEKLY("Weekly Plan")
}

data class StudyPlanTask(
    val id: String,
    val title: String,
    val subjectId: String? = null,
    val subjectName: String = "",
    val questionId: String? = null,
    val planPeriod: StudyPlanPeriod = StudyPlanPeriod.DAILY,
    val scheduledDateEpochDay: Long,
    val targetMinutes: Int = 30,
    val isCompleted: Boolean = false,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val notes: String = "",
    val createdAtEpochMs: Long = 0L,
    val completedAtEpochMs: Long? = null
)

enum class FlashcardRating(val label: String, val hint: String) {
    AGAIN("Again", "10 min • Difficult"),
    HARD("Hard", "1 day"),
    GOOD("Good", "3+ days"),
    EASY("Easy", "4–7+ days")
}

data class FlashcardItem(
    val id: String,
    val questionId: String? = null,
    val subjectId: String? = null,
    val subjectName: String = "",
    val chapterTitle: String = "",
    val frontPrompt: String,
    val backAnswer: String,
    val diagramSpec: MedicalDiagramSpec? = null,
    val isDifficult: Boolean = false,
    val repetitions: Int = 0,
    val intervalDays: Int = 0,
    val easeFactor: Float = 2.5f,
    val nextReviewAtEpochMs: Long = 0L,
    val lastReviewedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = 0L
)

data class RevisionBookEntry(
    val id: String,
    val questionId: String,
    val subjectId: String,
    val subjectName: String,
    val chapterTitle: String,
    val originalQuestion: String,
    val marks: Int = 5,
    val personalNotes: String = "",
    val savedAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val starCount: Int = 0,
    val originalStarMark: String = "",
    val isBookmarked: Boolean = false,
    val hasCachedNote: Boolean = false,
    val hasDiagrams: Boolean = false
)

data class Stage4StudySummary(
    val todayPendingTasks: Int = 0,
    val todayCompletedTasks: Int = 0,
    val dueFlashcards: Int = 0,
    val difficultFlashcards: Int = 0,
    val totalFlashcards: Int = 0,
    val revisionBookCount: Int = 0,
    val masteredVivaStations: Int = 0,
    val totalVivaStations: Int = 0,
    val completedMockExams: Int = 0
)

enum class VivaStationCategory(val label: String) {
    INSTRUMENTS_SPOTTERS("Instruments & Spotters"),
    CLINICAL_CASES("Clinical Cases"),
    VIVA_VOCE("Table Viva"),
    SPECIMENS_BIOSTATS("Specimens & Biostatistics")
}

@kotlinx.serialization.Serializable
data class VivaQuestionItem(
    val prompt: String,
    val modelAnswer: String,
    val examinerTrap: String = "",
    val marksOrWeight: String = "Viva Q"
)

data class PracticalVivaStation(
    val id: String,
    val subjectId: String,
    val subjectName: String,
    val category: VivaStationCategory,
    val title: String,
    val scenarioSummary: String,
    val identificationClues: List<String> = emptyList(),
    val questions: List<VivaQuestionItem> = emptyList(),
    val linkedDiagram: MedicalDiagramSpec? = null,
    val isMastered: Boolean = false,
    val isCustomOrAi: Boolean = false,
    val createdAtEpochMs: Long = 0L
)

@kotlinx.serialization.Serializable
data class TimedExamQuestionProgress(
    val questionId: String,
    val originalText: String,
    val marks: Int,
    val starMark: String = "",
    val studentOutline: String = "",
    val checkedHeadings: List<String> = emptyList(),
    val diagramChecked: Boolean = false,
    val selfScoreOutOfMarks: Int = 0
)

data class TimedExamAttempt(
    val id: String,
    val title: String,
    val subjectId: String? = null,
    val subjectName: String = "Mixed Third MBBS",
    val totalMarks: Int,
    val durationMinutes: Int,
    val scoredMarks: Int,
    val completedAtEpochMs: Long,
    val items: List<TimedExamQuestionProgress> = emptyList()
)

enum class MockExamPreset(
    val label: String,
    val description: String,
    val laqCount: Int,
    val saqCount: Int,
    val durationMinutes: Int,
    val highYieldOnly: Boolean
) {
    QUICK_SAQ_DRILL(
        label = "Quick SAQ Drill • 20m",
        description = "4 Short Answer Questions (5M each) = 20 Marks",
        laqCount = 0,
        saqCount = 4,
        durationMinutes = 20,
        highYieldOnly = false
    ),
    ASRAM_MINI_PAPER(
        label = "ASRAM Mini-Paper • 45m",
        description = "1 LAQ (10M) + 2 SAQs (5M each) = 20 Marks",
        laqCount = 1,
        saqCount = 2,
        durationMinutes = 45,
        highYieldOnly = false
    ),
    HIGH_YIELD_GAUNTLET(
        label = "High-Yield 5★+ Gauntlet • 50m",
        description = "2 LAQs (10M) + 2 SAQs (5M) = 30 Marks (5★+ TM only)",
        laqCount = 2,
        saqCount = 2,
        durationMinutes = 50,
        highYieldOnly = true
    )
}

data class MockExamRubric(
    val questionId: String,
    val expectedHeadings: List<String>,
    val expectedDiagrams: List<String>,
    val quickSummary: String,
    val hasCachedNote: Boolean
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
