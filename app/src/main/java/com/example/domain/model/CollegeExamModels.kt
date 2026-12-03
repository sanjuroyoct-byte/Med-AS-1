package com.example.domain.model

enum class AdminRoleType(val label: String) {
    SUPER_ADMIN("Super Admin"),
    COLLEGE_ADMIN("College Admin"),
    EVALUATOR("Faculty Evaluator");

    companion object {
        fun fromRaw(raw: String?): AdminRoleType? =
            entries.firstOrNull { it.name == raw }
    }
}

data class AdminAccessState(
    val uid: String = "",
    val email: String? = null,
    val isAdmin: Boolean = false,
    val role: AdminRoleType? = null,
    val assignedCollegeIds: List<String> = emptyList(),
    val statusNote: String = ""
) {
    fun canManageCollege(collegeId: String): Boolean {
        if (!isAdmin) return false
        return role == AdminRoleType.SUPER_ADMIN || collegeId in assignedCollegeIds
    }
}

data class CollegeItem(
    val id: String,
    val name: String,
    val shortCode: String,
    val universityName: String,
    val city: String = "",
    val openCatalog: Boolean = false,
    val active: Boolean = true,
    val adminUids: List<String> = emptyList(),
    val createdByUid: String = ""
)

data class CollegeAcademicYearItem(
    val id: String,
    val collegeId: String,
    val title: String,
    val yearOrder: Int,
    val adminUids: List<String> = emptyList()
)

data class CollegeBatchItem(
    val id: String,
    val collegeId: String,
    val academicYearId: String,
    val name: String,
    val admissionYear: Int,
    val adminUids: List<String> = emptyList()
)

enum class CollegeExamType(val label: String) {
    FIRST_INTERNAL("1st Internal"),
    SECOND_INTERNAL("2nd Internal"),
    PRE_UNIVERSITY("Pre-University"),
    UNIVERSITY_FINAL("University Final");

    companion object {
        fun fromRaw(raw: String?): CollegeExamType =
            entries.firstOrNull { it.name == raw } ?: FIRST_INTERNAL
    }
}

data class CollegeExaminationItem(
    val id: String,
    val collegeId: String,
    val academicYearId: String,
    val batchId: String,
    val examType: CollegeExamType,
    val title: String,
    val startDateEpochDay: Long,
    val endDateEpochDay: Long,
    val circularSummary: String = "",
    val published: Boolean = false,
    val collegeAdminUids: List<String> = emptyList()
)

data class CollegeExamSubjectItem(
    val id: String,
    val collegeId: String,
    val examId: String,
    val subjectId: String,
    val subjectName: String,
    val examDateEpochDay: Long,
    val maxMarks: Int = 100,
    val published: Boolean = false,
    val verified: Boolean = false,
    val collegeAdminUids: List<String> = emptyList()
)

enum class SyllabusDocType(val label: String) {
    SYLLABUS_PDF("Official Syllabus PDF"),
    CIRCULAR("Exam Circular"),
    TIMETABLE("Exam Timetable"),
    TOPIC_LIST("Subject Topic List");

    companion object {
        fun fromRaw(raw: String?): SyllabusDocType =
            entries.firstOrNull { it.name == raw } ?: SYLLABUS_PDF
    }
}

enum class SyllabusExtractionStatus(val label: String) {
    VERIFIED("Verified"),
    NEEDS_REVIEW("Needs Review"),
    INCOMPLETE_SCANNED("Incomplete / Scanned"),
    INVALID_FILE("Invalid File");

    companion object {
        fun fromRaw(raw: String?): SyllabusExtractionStatus =
            entries.firstOrNull { it.name == raw } ?: NEEDS_REVIEW
    }
}

data class CollegeSyllabusDocItem(
    val id: String,
    val collegeId: String,
    val examId: String,
    val docType: SyllabusDocType,
    val documentName: String,
    val sourceLabel: String,
    val storagePath: String = "",
    val downloadUrl: String = "",
    val extractionStatus: SyllabusExtractionStatus = SyllabusExtractionStatus.NEEDS_REVIEW,
    val extractedPreviewText: String = "",
    val published: Boolean = false,
    val uploadedByUid: String = "",
    val uploadedAtEpochMs: Long = 0L,
    val collegeAdminUids: List<String> = emptyList()
)

enum class SyllabusDifficulty(val label: String, val weightMultiplier: Float) {
    EASY("Foundational", 0.85f),
    MODERATE("Standard", 1.0f),
    HIGH_YIELD("High-Yield / Tough", 1.35f);

    companion object {
        fun fromRaw(raw: String?): SyllabusDifficulty =
            entries.firstOrNull { it.name == raw } ?: MODERATE
    }
}

data class CollegeSyllabusNodeItem(
    val id: String,
    val collegeId: String,
    val examId: String,
    val subjectId: String,
    val subjectName: String,
    val chapterTitle: String,
    val topicTitle: String,
    val subtopicTitle: String = "",
    val difficulty: SyllabusDifficulty = SyllabusDifficulty.MODERATE,
    val estimatedMinutes: Int = 45,
    val orderIndex: Int = 0,
    val sourceDocId: String = "",
    val verified: Boolean = false,
    val published: Boolean = false,
    val mappedTmQuestionIds: List<String> = emptyList(),
    val collegeAdminUids: List<String> = emptyList()
)

data class CollegePracticeTestItem(
    val id: String,
    val collegeId: String,
    val examId: String,
    val title: String,
    val subjectName: String,
    val durationMinutes: Int,
    val totalMarks: Int,
    val questionIds: List<String> = emptyList(),
    val published: Boolean = false,
    val collegeAdminUids: List<String> = emptyList()
)

data class CollegeEnrollmentItem(
    val id: String,
    val studentUid: String,
    val studentEmail: String = "",
    val studentName: String = "",
    val collegeId: String,
    val collegeName: String,
    val academicYearId: String,
    val batchId: String,
    val assignedExamIds: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val status: String = "ACTIVE",
    val createdByUid: String = ""
)

data class CollegeStudentProgressItem(
    val studentUid: String,
    val studentName: String,
    val academicYearId: String,
    val batchId: String,
    val completedTopicsCount: Int,
    val totalTopicsCount: Int,
    val completedQuestionsCount: Int,
    val writtenAnswersCount: Int,
    val studyMinutesLogged: Int
)

enum class StudyPhaseType(val label: String, val shortTag: String) {
    FIRST_TIME_STUDY("First-time study", "Study 1"),
    CONCEPT_UNDERSTANDING("Concept understanding", "Concept"),
    NOTES_PREPARATION("Notes preparation", "Notes"),
    QUESTION_PRACTICE("Question practice", "Q-Practice"),
    FIRST_REVISION("First revision", "Rev 1"),
    FINAL_REVISION("Final revision", "Final Rev")
}

data class GeneratedExamStudyBlock(
    val id: String,
    val nodeId: String,
    val subjectId: String,
    val subjectName: String,
    val chapterTitle: String,
    val topicTitle: String,
    val phase: StudyPhaseType,
    val scheduledDateEpochDay: Long,
    val durationMinutes: Int,
    val examDateEpochDay: Long,
    val difficulty: SyllabusDifficulty,
    val isCompleted: Boolean = false
)

enum class HandwrittenSubmissionStatus(val label: String) {
    DRAFT("Draft"),
    SUBMITTED("Submitted"),
    UNDER_EVALUATION("Under Evaluation"),
    AI_FEEDBACK_AVAILABLE("AI Feedback Available"),
    EVALUATED("Evaluated"),
    REVISION_REQUIRED("Revision Required");

    companion object {
        fun fromRaw(raw: String?): HandwrittenSubmissionStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

data class HandwrittenPageItem(
    val pageOrder: Int,
    val fileName: String,
    val mimeType: String,
    val storagePath: String = "",
    val downloadUrl: String = "",
    val localUriString: String = ""
)

data class AiHandwritingEvaluation(
    val isSuggestionOnly: Boolean = true,
    val extractedText: String = "",
    val detectedConcepts: List<String> = emptyList(),
    val coveredPoints: List<String> = emptyList(),
    val missingPoints: List<String> = emptyList(),
    val factualErrors: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val suggestedIndicativeScore: Int = 0,
    val evaluatedAtEpochMs: Long = 0L,
    val disclaimer: String = "AI feedback is advisory only. Official marks are awarded solely by your college faculty evaluator."
)

data class HumanAnswerEvaluation(
    val awardedMarks: Int,
    val maxMarks: Int,
    val coveredPoints: List<String> = emptyList(),
    val missingPoints: List<String> = emptyList(),
    val incorrectStatements: List<String> = emptyList(),
    val evaluatorComments: String = "",
    val modelAnswer: String = "",
    val improvementSuggestions: String = "",
    val evaluatorUid: String = "",
    val evaluatorName: String = "",
    val evaluatedAtEpochMs: Long = 0L
)

data class HandwrittenAnswerSubmissionItem(
    val id: String,
    val studentUid: String,
    val studentName: String,
    val studentEmail: String = "",
    val collegeId: String,
    val examId: String,
    val subjectId: String,
    val subjectName: String,
    val chapterId: String = "",
    val chapterTitle: String,
    val topicTitle: String = "",
    val questionId: String,
    val questionText: String,
    val questionType: String,
    val maxMarks: Int,
    val status: HandwrittenSubmissionStatus,
    val pages: List<HandwrittenPageItem> = emptyList(),
    val aiEvaluation: AiHandwritingEvaluation? = null,
    val humanEvaluation: HumanAnswerEvaluation? = null,
    val studentNotes: String = "",
    val submittedAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long = 0L,
    val collegeAdminUids: List<String> = emptyList()
)
