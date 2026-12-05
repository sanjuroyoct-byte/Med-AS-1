package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "parent_profiles",
    indices = [
        Index("verified_contact")
    ]
)
data class ParentProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "parent_uid") val parentUid: String,
    @ColumnInfo(name = "full_name") val fullName: String,
    val email: String = "",
    @ColumnInfo(name = "phone_number") val phoneNumber: String = "",
    @ColumnInfo(name = "verified_contact") val verifiedContact: String = "",
    @ColumnInfo(name = "auth_provider") val authProvider: String = "EMAIL",
    @ColumnInfo(name = "is_contact_verified") val isContactVerified: Boolean = false,
    @ColumnInfo(name = "active_link_count") val activeLinkCount: Int = 0,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "student_profiles",
    indices = [
        Index("student_code"),
        Index("email")
    ]
)
data class StudentProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_code") val studentCode: String,
    @ColumnInfo(name = "full_name") val fullName: String,
    val email: String = "",
    @ColumnInfo(name = "college_name") val collegeName: String = "",
    @ColumnInfo(name = "academic_year_label") val academicYearLabel: String = "",
    @ColumnInfo(name = "batch_label") val batchLabel: String = "",
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "parent_invitations",
    indices = [
        Index(value = ["code_hash"], unique = true),
        Index("student_uid"),
        Index("status"),
        Index("expires_at_epoch_ms")
    ]
)
data class ParentInvitationEntity(
    @PrimaryKey
    @ColumnInfo(name = "invitation_id") val invitationId: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_code") val studentCode: String,
    @ColumnInfo(name = "student_name") val studentName: String,
    @ColumnInfo(name = "code_hash") val codeHash: String,
    @ColumnInfo(name = "code_hint") val codeHint: String,
    val status: String = "ACTIVE",
    @ColumnInfo(name = "single_use") val singleUse: Boolean = true,
    @ColumnInfo(name = "created_by_admin_uid") val createdByAdminUid: String,
    @ColumnInfo(name = "created_by_admin_email") val createdByAdminEmail: String = "",
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "expires_at_epoch_ms") val expiresAtEpochMs: Long,
    @ColumnInfo(name = "redeemed_by_parent_uid") val redeemedByParentUid: String? = null,
    @ColumnInfo(name = "redeemed_at_epoch_ms") val redeemedAtEpochMs: Long? = null,
    @ColumnInfo(name = "revoked_by_admin_uid") val revokedByAdminUid: String? = null,
    @ColumnInfo(name = "revoked_at_epoch_ms") val revokedAtEpochMs: Long? = null,
    @ColumnInfo(name = "revoke_reason") val revokeReason: String = "",
    val synced: Boolean = false
)

@Entity(
    tableName = "parent_link_requests",
    indices = [
        Index("invitation_id"),
        Index("parent_uid"),
        Index("student_uid"),
        Index("status"),
        Index("requested_at_epoch_ms")
    ]
)
data class ParentLinkRequestEntity(
    @PrimaryKey
    @ColumnInfo(name = "request_id") val requestId: String,
    @ColumnInfo(name = "invitation_id") val invitationId: String,
    @ColumnInfo(name = "invitation_code_hint") val invitationCodeHint: String,
    @ColumnInfo(name = "parent_uid") val parentUid: String,
    @ColumnInfo(name = "parent_name") val parentName: String,
    @ColumnInfo(name = "parent_verified_contact") val parentVerifiedContact: String,
    @ColumnInfo(name = "parent_auth_provider") val parentAuthProvider: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_code") val studentCode: String,
    @ColumnInfo(name = "student_name") val studentName: String,
    val relationship: String,
    val status: String = "PENDING",
    @ColumnInfo(name = "requested_at_epoch_ms") val requestedAtEpochMs: Long,
    @ColumnInfo(name = "reviewed_at_epoch_ms") val reviewedAtEpochMs: Long? = null,
    @ColumnInfo(name = "reviewed_by_admin_uid") val reviewedByAdminUid: String? = null,
    @ColumnInfo(name = "reviewed_by_admin_email") val reviewedByAdminEmail: String = "",
    @ColumnInfo(name = "review_notes") val reviewNotes: String = "",
    val synced: Boolean = false
)

@Entity(
    tableName = "parent_student_links",
    indices = [
        Index("parent_uid"),
        Index("student_uid"),
        Index("status"),
        Index(value = ["parent_uid", "student_uid"], unique = true)
    ]
)
data class ParentStudentLinkEntity(
    @PrimaryKey
    @ColumnInfo(name = "link_id") val linkId: String,
    @ColumnInfo(name = "parent_uid") val parentUid: String,
    @ColumnInfo(name = "parent_name") val parentName: String,
    @ColumnInfo(name = "parent_verified_contact") val parentVerifiedContact: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_code") val studentCode: String,
    @ColumnInfo(name = "student_name") val studentName: String,
    val relationship: String,
    val status: String = "ACTIVE",
    @ColumnInfo(name = "approved_by_admin_uid") val approvedByAdminUid: String,
    @ColumnInfo(name = "approved_at_epoch_ms") val approvedAtEpochMs: Long,
    @ColumnInfo(name = "source_invitation_id") val sourceInvitationId: String,
    @ColumnInfo(name = "source_request_id") val sourceRequestId: String,
    @ColumnInfo(name = "revoked_by_admin_uid") val revokedByAdminUid: String? = null,
    @ColumnInfo(name = "revoked_at_epoch_ms") val revokedAtEpochMs: Long? = null,
    @ColumnInfo(name = "revoke_reason") val revokeReason: String = "",
    val synced: Boolean = false
)

@Entity(
    tableName = "access_audit_logs",
    indices = [
        Index("action"),
        Index("actor_uid"),
        Index("target_student_uid"),
        Index("target_parent_uid"),
        Index("timestamp_epoch_ms")
    ]
)
data class AccessAuditLogEntity(
    @PrimaryKey
    @ColumnInfo(name = "log_id") val logId: String,
    val action: String,
    @ColumnInfo(name = "actor_uid") val actorUid: String,
    @ColumnInfo(name = "actor_role") val actorRole: String,
    @ColumnInfo(name = "target_student_uid") val targetStudentUid: String = "",
    @ColumnInfo(name = "target_parent_uid") val targetParentUid: String = "",
    @ColumnInfo(name = "invitation_id") val invitationId: String = "",
    @ColumnInfo(name = "request_id") val requestId: String = "",
    @ColumnInfo(name = "link_id") val linkId: String = "",
    val details: String = "",
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "parent_admin_messages",
    indices = [
        Index("thread_id"),
        Index("parent_uid"),
        Index("student_uid"),
        Index("created_at_epoch_ms")
    ]
)
data class ParentAdminMessageEntity(
    @PrimaryKey
    @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "thread_id") val threadId: String,
    @ColumnInfo(name = "parent_uid") val parentUid: String,
    @ColumnInfo(name = "parent_name") val parentName: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_name") val studentName: String,
    @ColumnInfo(name = "sender_uid") val senderUid: String,
    @ColumnInfo(name = "sender_role") val senderRole: String,
    @ColumnInfo(name = "sender_name") val senderName: String,
    val subject: String = "",
    val body: String,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "is_read_by_admin") val isReadByAdmin: Boolean = false,
    @ColumnInfo(name = "is_read_by_parent") val isReadByParent: Boolean = false,
    val synced: Boolean = false
)

@Entity(
    tableName = "parent_notification_prefs"
)
data class ParentNotificationPrefsEntity(
    @PrimaryKey
    @ColumnInfo(name = "parent_uid") val parentUid: String,
    @ColumnInfo(name = "daily_schedule_completed") val dailyScheduleCompleted: Boolean = true,
    @ColumnInfo(name = "daily_test_submitted") val dailyTestSubmitted: Boolean = true,
    @ColumnInfo(name = "formal_exam_completed") val formalExamCompleted: Boolean = true,
    @ColumnInfo(name = "results_published") val resultsPublished: Boolean = true,
    @ColumnInfo(name = "missed_tests") val missedTests: Boolean = true,
    @ColumnInfo(name = "overdue_topics") val overdueTopics: Boolean = true,
    @ColumnInfo(name = "weekly_report_available") val weeklyReportAvailable: Boolean = true,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long = 0L,
    val synced: Boolean = false
)

@Entity(
    tableName = "parent_daily_reviews",
    indices = [
        Index(value = ["student_uid", "academic_epoch_day"], unique = true),
        Index("parent_uid"),
        Index("student_uid"),
        Index("academic_epoch_day"),
        Index("is_low_rating")
    ]
)
data class ParentDailyReviewEntity(
    @PrimaryKey
    @ColumnInfo(name = "review_id") val reviewId: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_name") val studentName: String,
    @ColumnInfo(name = "student_code") val studentCode: String,
    @ColumnInfo(name = "academic_epoch_day") val academicEpochDay: Long,
    @ColumnInfo(name = "parent_uid") val parentUid: String,
    @ColumnInfo(name = "parent_name") val parentName: String,
    @ColumnInfo(name = "parent_relationship") val parentRelationship: String,
    @ColumnInfo(name = "star_rating") val starRating: Int,
    val feedback: String = "",
    @ColumnInfo(name = "submitted_at_epoch_ms") val submittedAtEpochMs: Long,
    @ColumnInfo(name = "is_low_rating") val isLowRating: Boolean = false,
    @ColumnInfo(name = "admin_low_rating_reviewed") val adminLowRatingReviewed: Boolean = false,
    @ColumnInfo(name = "admin_low_rating_review_note") val adminLowRatingReviewNote: String = "",
    @ColumnInfo(name = "admin_reviewed_by_uid") val adminReviewedByUid: String? = null,
    @ColumnInfo(name = "admin_reviewed_at_epoch_ms") val adminReviewedAtEpochMs: Long? = null,
    @ColumnInfo(name = "is_admin_corrected") val isAdminCorrected: Boolean = false,
    @ColumnInfo(name = "original_star_rating") val originalStarRating: Int? = null,
    @ColumnInfo(name = "original_feedback") val originalFeedback: String? = null,
    @ColumnInfo(name = "correction_reason") val correctionReason: String = "",
    @ColumnInfo(name = "corrected_by_admin_uid") val correctedByAdminUid: String? = null,
    @ColumnInfo(name = "corrected_at_epoch_ms") val correctedAtEpochMs: Long? = null,
    val synced: Boolean = false
)

@Entity(
    tableName = "daily_schedule_unlock_controls",
    indices = [
        Index(value = ["student_uid", "target_epoch_day"], unique = true),
        Index("student_uid"),
        Index("target_epoch_day"),
        Index("admin_override_active")
    ]
)
data class DailyScheduleUnlockControlEntity(
    @PrimaryKey
    @ColumnInfo(name = "control_id") val controlId: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_name") val studentName: String,
    @ColumnInfo(name = "previous_academic_epoch_day") val previousAcademicEpochDay: Long,
    @ColumnInfo(name = "target_epoch_day") val targetEpochDay: Long,
    @ColumnInfo(name = "previous_topics_completed") val previousTopicsCompleted: Boolean = false,
    @ColumnInfo(name = "previous_daily_test_submitted") val previousDailyTestSubmitted: Boolean = false,
    @ColumnInfo(name = "parent_review_submitted") val parentReviewSubmitted: Boolean = false,
    @ColumnInfo(name = "parent_review_id") val parentReviewId: String? = null,
    @ColumnInfo(name = "admin_override_active") val adminOverrideActive: Boolean = false,
    @ColumnInfo(name = "override_by_admin_uid") val overrideByAdminUid: String? = null,
    @ColumnInfo(name = "override_by_admin_name") val overrideByAdminName: String = "",
    @ColumnInfo(name = "override_reason") val overrideReason: String = "",
    @ColumnInfo(name = "override_at_epoch_ms") val overrideAtEpochMs: Long? = null,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long = 0L,
    val synced: Boolean = false
)

@Entity(
    tableName = "parent_review_settings"
)
data class ParentReviewConfigEntity(
    @PrimaryKey
    @ColumnInfo(name = "policy_id") val policyId: String = "default",
    @ColumnInfo(name = "grace_period_hours") val gracePeriodHours: Int = 12,
    @ColumnInfo(name = "low_rating_threshold") val lowRatingThreshold: Int = 2,
    @ColumnInfo(name = "updated_by_admin_uid") val updatedByAdminUid: String = "",
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long = 0L,
    val synced: Boolean = false
)


