package com.example.domain.model

enum class MedAsUserRole {
    ADMIN,
    STUDENT,
    PARENT
}

enum class ParentRelationship(val displayLabel: String) {
    MOTHER("Mother"),
    FATHER("Father"),
    GUARDIAN("Guardian"),
    OTHER("Other");

    companion object {
        fun fromCode(raw: String?): ParentRelationship =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: GUARDIAN
    }
}

enum class ParentAuthProvider(val displayLabel: String) {
    GOOGLE("Google Verified Email"),
    EMAIL("Verified Email"),
    PHONE("Verified Phone OTP");

    companion object {
        fun fromCode(raw: String?): ParentAuthProvider =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: EMAIL
    }
}

enum class ParentInvitationStatus(val displayLabel: String) {
    ACTIVE("Active"),
    REDEEMED("Redeemed"),
    EXPIRED("Expired"),
    REVOKED("Revoked");

    companion object {
        fun fromCode(raw: String?): ParentInvitationStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ACTIVE
    }
}

enum class ParentLinkRequestStatus(val displayLabel: String) {
    PENDING("Pending Admin Approval"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromCode(raw: String?): ParentLinkRequestStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

enum class ParentStudentLinkStatus(val displayLabel: String) {
    ACTIVE("Active"),
    REVOKED("Revoked");

    companion object {
        fun fromCode(raw: String?): ParentStudentLinkStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: REVOKED
    }
}

data class ParentProfile(
    val parentUid: String,
    val fullName: String,
    val email: String = "",
    val phoneNumber: String = "",
    val verifiedContact: String = "",
    val authProvider: ParentAuthProvider = ParentAuthProvider.EMAIL,
    val isContactVerified: Boolean = false,
    val activeLinkCount: Int = 0,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

data class StudentProfile(
    val studentUid: String,
    val studentCode: String,
    val fullName: String,
    val email: String = "",
    val collegeName: String = "",
    val academicYearLabel: String = "",
    val batchLabel: String = "",
    val isActive: Boolean = true,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

data class ParentInvitation(
    val invitationId: String,
    val studentUid: String,
    val studentCode: String,
    val studentName: String,
    val codeHash: String,
    val codeHint: String,
    val status: ParentInvitationStatus,
    val singleUse: Boolean = true,
    val createdByAdminUid: String,
    val createdByAdminEmail: String = "",
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val redeemedByParentUid: String? = null,
    val redeemedAtEpochMs: Long? = null,
    val revokedByAdminUid: String? = null,
    val revokedAtEpochMs: Long? = null,
    val revokeReason: String = ""
) {
    fun effectiveStatus(nowMs: Long = System.currentTimeMillis()): ParentInvitationStatus {
        return if (status == ParentInvitationStatus.ACTIVE && nowMs >= expiresAtEpochMs) {
            ParentInvitationStatus.EXPIRED
        } else {
            status
        }
    }
}

/**
 * Returned ONLY ONCE immediately after admin generates an invitation.
 * Plaintext code is never persisted in Room or Firestore.
 */
data class GeneratedParentInvitation(
    val invitation: ParentInvitation,
    val plaintextCode: String
)

data class ParentLinkRequest(
    val requestId: String,
    val invitationId: String,
    val invitationCodeHint: String,
    val parentUid: String,
    val parentName: String,
    val parentVerifiedContact: String,
    val parentAuthProvider: ParentAuthProvider,
    val studentUid: String,
    val studentCode: String,
    val studentName: String,
    val relationship: ParentRelationship,
    val status: ParentLinkRequestStatus,
    val requestedAtEpochMs: Long,
    val reviewedAtEpochMs: Long? = null,
    val reviewedByAdminUid: String? = null,
    val reviewedByAdminEmail: String = "",
    val reviewNotes: String = ""
)

data class ParentStudentLink(
    val linkId: String,
    val parentUid: String,
    val parentName: String,
    val parentVerifiedContact: String,
    val studentUid: String,
    val studentCode: String,
    val studentName: String,
    val relationship: ParentRelationship,
    val status: ParentStudentLinkStatus,
    val approvedByAdminUid: String,
    val approvedAtEpochMs: Long,
    val sourceInvitationId: String,
    val sourceRequestId: String,
    val revokedByAdminUid: String? = null,
    val revokedAtEpochMs: Long? = null,
    val revokeReason: String = ""
)

data class AccessAuditLogEntry(
    val logId: String,
    val action: String,
    val actorUid: String,
    val actorRole: MedAsUserRole,
    val targetStudentUid: String = "",
    val targetParentUid: String = "",
    val invitationId: String = "",
    val requestId: String = "",
    val linkId: String = "",
    val details: String = "",
    val timestampEpochMs: Long
)

/**
 * Strict read-only published assessment result visible to authorized parents.
 * Never includes unpublished AI evaluation reports or draft marks.
 */
data class ParentPublishedResultItem(
    val submissionId: String,
    val assessmentKind: AssessmentKind,
    val assessmentTitle: String,
    val subjectName: String,
    val scheduledDateEpochDay: Long,
    val finalApprovedMarks: Double,
    val maxMarks: Int,
    val percentage: Int,
    val passed: Boolean,
    val submittedAtEpochMs: Long?,
    val publishedFeedback: String = ""
)

data class ParentPeriodProgressSummary(
    val periodLabel: String,
    val daysWindow: Int,
    val scheduledTopicsCount: Int,
    val completedTopicsCount: Int,
    val topicCompletionPercent: Int,
    val publishedDailyTestsCount: Int,
    val publishedFormalExamsCount: Int,
    val averagePublishedScorePercent: Int?
)

data class ParentAcademicNotification(
    val id: String,
    val title: String,
    val message: String,
    val category: String,
    val timestampEpochMs: Long
)

data class ParentFormalExamNotice(
    val examId: String,
    val title: String,
    val subjectName: String,
    val examDateEpochDay: Long,
    val maxMarks: Int,
    val lifecycleState: FormalExamLifecycle
)

/**
 * Strict read-only academic snapshot for an authorized linked student.
 * Populated ONLY when an ACTIVE parent_student_links record exists for (parentUid, studentUid).
 */
data class ParentStudentAcademicReport(
    val link: ParentStudentLink,
    val studentProfile: StudentProfile,
    val todayTopics: List<DailyScheduleTopic>,
    val recentScheduleTopics: List<DailyScheduleTopic>,
    val overallTopicCompletionPercent: Int,
    val publishedDailyTestResults: List<ParentPublishedResultItem>,
    val publishedFormalExamResults: List<ParentPublishedResultItem>,
    val upcomingFormalExams: List<ParentFormalExamNotice>,
    val weeklyReport: ParentPeriodProgressSummary,
    val monthlyReport: ParentPeriodProgressSummary,
    val academicNotifications: List<ParentAcademicNotification>,
    val generatedAtEpochMs: Long
)
