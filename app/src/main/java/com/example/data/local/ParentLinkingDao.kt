package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ParentLinkingDao {

    // --- Parent Profiles ---
    @Query("SELECT * FROM parent_profiles WHERE parent_uid = :parentUid LIMIT 1")
    fun observeParentProfile(parentUid: String): Flow<ParentProfileEntity?>

    @Query("SELECT * FROM parent_profiles WHERE parent_uid = :parentUid LIMIT 1")
    suspend fun getParentProfileSync(parentUid: String): ParentProfileEntity?

    @Query("SELECT * FROM parent_profiles ORDER BY updated_at_epoch_ms DESC")
    fun observeAllParentProfiles(): Flow<List<ParentProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParentProfile(profile: ParentProfileEntity)

    @Query("UPDATE parent_profiles SET active_link_count = :count, updated_at_epoch_ms = :updatedAtMs, synced = 0 WHERE parent_uid = :parentUid")
    suspend fun updateParentActiveLinkCount(parentUid: String, count: Int, updatedAtMs: Long)

    // --- Student Profiles ---
    @Query("SELECT * FROM student_profiles WHERE is_active = 1 ORDER BY full_name ASC")
    fun observeActiveStudents(): Flow<List<StudentProfileEntity>>

    @Query("SELECT * FROM student_profiles ORDER BY full_name ASC")
    suspend fun getAllStudentsSync(): List<StudentProfileEntity>

    @Query("SELECT * FROM student_profiles WHERE student_uid = :studentUid LIMIT 1")
    suspend fun getStudentProfileSync(studentUid: String): StudentProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudentProfile(profile: StudentProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudentProfiles(profiles: List<StudentProfileEntity>)

    // --- Parent Invitations ---
    @Query("SELECT * FROM parent_invitations ORDER BY created_at_epoch_ms DESC")
    fun observeAllInvitations(): Flow<List<ParentInvitationEntity>>

    @Query("SELECT * FROM parent_invitations WHERE student_uid = :studentUid ORDER BY created_at_epoch_ms DESC")
    fun observeInvitationsForStudent(studentUid: String): Flow<List<ParentInvitationEntity>>

    @Query("SELECT * FROM parent_invitations WHERE invitation_id = :invitationId LIMIT 1")
    suspend fun getInvitationByIdSync(invitationId: String): ParentInvitationEntity?

    @Query("SELECT * FROM parent_invitations WHERE code_hash = :codeHash LIMIT 1")
    suspend fun getInvitationByCodeHashSync(codeHash: String): ParentInvitationEntity?

    @Query("SELECT * FROM parent_invitations ORDER BY created_at_epoch_ms DESC")
    suspend fun getAllInvitationsSync(): List<ParentInvitationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvitation(invitation: ParentInvitationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvitations(invitations: List<ParentInvitationEntity>)

    // --- Parent Link Requests ---
    @Query("SELECT * FROM parent_link_requests ORDER BY requested_at_epoch_ms DESC")
    fun observeAllLinkRequests(): Flow<List<ParentLinkRequestEntity>>

    @Query("SELECT * FROM parent_link_requests WHERE status = 'PENDING' ORDER BY requested_at_epoch_ms ASC")
    fun observePendingLinkRequests(): Flow<List<ParentLinkRequestEntity>>

    @Query("SELECT * FROM parent_link_requests WHERE parent_uid = :parentUid ORDER BY requested_at_epoch_ms DESC")
    fun observeLinkRequestsForParent(parentUid: String): Flow<List<ParentLinkRequestEntity>>

    @Query("SELECT * FROM parent_link_requests WHERE request_id = :requestId LIMIT 1")
    suspend fun getLinkRequestByIdSync(requestId: String): ParentLinkRequestEntity?

    @Query("SELECT * FROM parent_link_requests WHERE parent_uid = :parentUid AND student_uid = :studentUid AND status = 'PENDING' LIMIT 1")
    suspend fun getPendingRequestForPairSync(parentUid: String, studentUid: String): ParentLinkRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinkRequest(request: ParentLinkRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinkRequests(requests: List<ParentLinkRequestEntity>)

    // --- Parent-Student Links ---
    @Query("SELECT * FROM parent_student_links ORDER BY approved_at_epoch_ms DESC")
    fun observeAllLinks(): Flow<List<ParentStudentLinkEntity>>

    @Query("SELECT * FROM parent_student_links WHERE parent_uid = :parentUid AND status = 'ACTIVE' ORDER BY student_name ASC")
    fun observeActiveLinksForParent(parentUid: String): Flow<List<ParentStudentLinkEntity>>

    @Query("SELECT * FROM parent_student_links WHERE parent_uid = :parentUid ORDER BY approved_at_epoch_ms DESC")
    fun observeAllLinksForParent(parentUid: String): Flow<List<ParentStudentLinkEntity>>

    @Query("SELECT * FROM parent_student_links WHERE student_uid = :studentUid ORDER BY approved_at_epoch_ms DESC")
    fun observeLinksForStudent(studentUid: String): Flow<List<ParentStudentLinkEntity>>

    @Query("SELECT * FROM parent_student_links WHERE link_id = :linkId LIMIT 1")
    suspend fun getLinkByIdSync(linkId: String): ParentStudentLinkEntity?

    @Query("SELECT * FROM parent_student_links WHERE parent_uid = :parentUid AND student_uid = :studentUid LIMIT 1")
    suspend fun getLinkForPairSync(parentUid: String, studentUid: String): ParentStudentLinkEntity?

    @Query("SELECT COUNT(*) FROM parent_student_links WHERE parent_uid = :parentUid AND status = 'ACTIVE'")
    suspend fun countActiveLinksForParentSync(parentUid: String): Int

    @Query("SELECT * FROM parent_student_links WHERE parent_uid = :parentUid AND status = 'ACTIVE'")
    suspend fun getActiveLinksForParentSync(parentUid: String): List<ParentStudentLinkEntity>

    @Query("SELECT * FROM parent_student_links WHERE student_uid = :studentUid AND status = 'ACTIVE'")
    suspend fun getActiveLinksForStudentSync(studentUid: String): List<ParentStudentLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLink(link: ParentStudentLinkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinks(links: List<ParentStudentLinkEntity>)

    // --- Access Audit Logs ---
    @Query("SELECT * FROM access_audit_logs ORDER BY timestamp_epoch_ms DESC LIMIT :limit")
    fun observeRecentAuditLogs(limit: Int = 150): Flow<List<AccessAuditLogEntity>>

    @Query("SELECT * FROM access_audit_logs ORDER BY timestamp_epoch_ms DESC")
    suspend fun getAllAuditLogsSync(): List<AccessAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AccessAuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogs(logs: List<AccessAuditLogEntity>)

    // --- Parent-Admin Secure Communication ---
    @Query("SELECT * FROM parent_admin_messages WHERE parent_uid = :parentUid AND student_uid = :studentUid ORDER BY created_at_epoch_ms ASC")
    fun observeMessagesForParentAndStudent(parentUid: String, studentUid: String): Flow<List<ParentAdminMessageEntity>>

    @Query("SELECT * FROM parent_admin_messages WHERE parent_uid = :parentUid ORDER BY created_at_epoch_ms DESC")
    fun observeMessagesForParent(parentUid: String): Flow<List<ParentAdminMessageEntity>>

    @Query("SELECT * FROM parent_admin_messages ORDER BY created_at_epoch_ms DESC")
    fun observeAllParentAdminMessages(): Flow<List<ParentAdminMessageEntity>>

    @Query("SELECT * FROM parent_admin_messages WHERE parent_uid = :parentUid AND student_uid = :studentUid ORDER BY created_at_epoch_ms ASC")
    suspend fun getMessagesForParentAndStudentSync(parentUid: String, studentUid: String): List<ParentAdminMessageEntity>

    @Query("UPDATE parent_admin_messages SET is_read_by_parent = 1, synced = 0 WHERE parent_uid = :parentUid AND student_uid = :studentUid AND sender_role = 'ADMIN'")
    suspend fun markAdminRepliesReadByParent(parentUid: String, studentUid: String)

    @Query("UPDATE parent_admin_messages SET is_read_by_admin = 1, synced = 0 WHERE thread_id = :threadId AND sender_role = 'PARENT'")
    suspend fun markParentMessagesReadByAdmin(threadId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ParentAdminMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<ParentAdminMessageEntity>)

    // --- Parent Notification Preferences ---
    @Query("SELECT * FROM parent_notification_prefs WHERE parent_uid = :parentUid LIMIT 1")
    fun observeNotificationPrefs(parentUid: String): Flow<ParentNotificationPrefsEntity?>

    @Query("SELECT * FROM parent_notification_prefs WHERE parent_uid = :parentUid LIMIT 1")
    suspend fun getNotificationPrefsSync(parentUid: String): ParentNotificationPrefsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotificationPrefs(prefs: ParentNotificationPrefsEntity)

    // --- Parent Daily Satisfaction Reviews (1 review per student per academic day) ---
    @Query("SELECT * FROM parent_daily_reviews ORDER BY academic_epoch_day DESC, submitted_at_epoch_ms DESC")
    fun observeAllDailyReviews(): Flow<List<ParentDailyReviewEntity>>

    @Query("SELECT * FROM parent_daily_reviews WHERE student_uid = :studentUid ORDER BY academic_epoch_day DESC")
    fun observeDailyReviewsForStudent(studentUid: String): Flow<List<ParentDailyReviewEntity>>

    @Query("SELECT * FROM parent_daily_reviews WHERE student_uid = :studentUid AND academic_epoch_day = :epochDay LIMIT 1")
    suspend fun getDailyReviewForStudentDaySync(studentUid: String, epochDay: Long): ParentDailyReviewEntity?

    @Query("SELECT * FROM parent_daily_reviews WHERE review_id = :reviewId LIMIT 1")
    suspend fun getDailyReviewByIdSync(reviewId: String): ParentDailyReviewEntity?

    @Query("SELECT * FROM parent_daily_reviews WHERE student_uid = :studentUid ORDER BY academic_epoch_day DESC")
    suspend fun getDailyReviewsForStudentSync(studentUid: String): List<ParentDailyReviewEntity>

    @Query("SELECT * FROM parent_daily_reviews ORDER BY academic_epoch_day DESC, submitted_at_epoch_ms DESC")
    suspend fun getAllDailyReviewsSync(): List<ParentDailyReviewEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDailyReviewStrict(review: ParentDailyReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyReview(review: ParentDailyReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyReviews(reviews: List<ParentDailyReviewEntity>)

    // --- Next-Day Schedule Unlock Controls ---
    @Query("SELECT * FROM daily_schedule_unlock_controls ORDER BY target_epoch_day DESC")
    fun observeAllUnlockControls(): Flow<List<DailyScheduleUnlockControlEntity>>

    @Query("SELECT * FROM daily_schedule_unlock_controls WHERE student_uid = :studentUid ORDER BY target_epoch_day DESC")
    fun observeUnlockControlsForStudent(studentUid: String): Flow<List<DailyScheduleUnlockControlEntity>>

    @Query("SELECT * FROM daily_schedule_unlock_controls WHERE student_uid = :studentUid AND target_epoch_day = :targetEpochDay LIMIT 1")
    suspend fun getUnlockControlSync(studentUid: String, targetEpochDay: Long): DailyScheduleUnlockControlEntity?

    @Query("SELECT * FROM daily_schedule_unlock_controls WHERE student_uid = :studentUid ORDER BY target_epoch_day DESC")
    suspend fun getUnlockControlsForStudentSync(studentUid: String): List<DailyScheduleUnlockControlEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnlockControl(control: DailyScheduleUnlockControlEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnlockControls(controls: List<DailyScheduleUnlockControlEntity>)

    // --- Parent Review Grace Period & Low Rating Policy ---
    @Query("SELECT * FROM parent_review_settings WHERE policy_id = 'default' LIMIT 1")
    fun observeReviewPolicyConfig(): Flow<ParentReviewConfigEntity?>

    @Query("SELECT * FROM parent_review_settings WHERE policy_id = 'default' LIMIT 1")
    suspend fun getReviewPolicyConfigSync(): ParentReviewConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReviewPolicyConfig(config: ParentReviewConfigEntity)
}


