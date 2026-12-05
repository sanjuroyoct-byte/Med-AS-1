package com.example.data.parent

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.academic.AcademicDateUtils
import com.example.data.local.AcademicAssessmentDao
import com.example.data.local.AccessAuditLogEntity
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.DailyScheduleTopicEntity
import com.example.data.local.FormalExaminationEntity
import com.example.data.local.ParentAdminMessageEntity
import com.example.data.local.ParentInvitationEntity
import com.example.data.local.ParentLinkRequestEntity
import com.example.data.local.ParentLinkingDao
import com.example.data.local.ParentNotificationPrefsEntity
import com.example.data.local.ParentProfileEntity
import com.example.data.local.ParentStudentLinkEntity
import com.example.data.local.StudentProfileEntity
import com.example.domain.model.AccessAuditLogEntry
import com.example.domain.model.AdminEvaluationReview
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.FormalExamLifecycle
import com.example.domain.model.GeneratedParentInvitation
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.ParentAcademicNotification
import com.example.domain.model.ParentAdminMessage
import com.example.domain.model.ParentAnalyticsSnapshot
import com.example.domain.model.ParentAssessmentRecord
import com.example.domain.model.ParentAuthProvider
import com.example.domain.model.ParentDailyActivityPoint
import com.example.domain.model.ParentFormalExamNotice
import com.example.domain.model.ParentInvitation
import com.example.domain.model.ParentInvitationStatus
import com.example.domain.model.ParentLinkRequest
import com.example.domain.model.ParentLinkRequestStatus
import com.example.domain.model.ParentMarkStatus
import com.example.domain.model.ParentMonitoringSnapshot
import com.example.domain.model.ParentNotificationCategory
import com.example.domain.model.ParentNotificationPreferences
import com.example.domain.model.ParentPeriodProgressSummary
import com.example.domain.model.ParentProfile
import com.example.domain.model.ParentRelationship
import com.example.domain.model.ParentStudentLink
import com.example.domain.model.ParentStudentLinkStatus
import com.example.domain.model.ParentSubjectProgress
import com.example.domain.model.ParentWeeklyReportDetail
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.StudentProfile
import com.example.domain.model.StudentSharedDataCategory
import com.example.domain.model.SubmissionWorkflowStatus
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

class ParentMonitoringRepository(
    private val context: Context,
    private val parentDao: ParentLinkingDao,
    private val academicDao: AcademicAssessmentDao,
    private val enableCloudSync: Boolean = true
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val secureRandom = SecureRandom()

    private fun firestoreOrNull(): FirebaseFirestore? {
        if (!enableCloudSync) return null
        return runCatching {
            val dbId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.onFailure {
            Log.w(TAG, "Firestore unavailable for ParentMonitoringRepository; using local Room", it)
        }.getOrNull()
    }

    // =========================================================================
    // ROLE & ACCESS INTEGRITY GUARDS
    // =========================================================================

    private fun requireAdmin(isAdmin: Boolean, actionLabel: String) {
        if (!isAdmin) {
            throw SecurityException("Administrator role required for: $actionLabel")
        }
    }

    /**
     * Explicit read-only guard for Parent role.
     * Prevents parent sessions from performing student/admin mutations on academic records.
     */
    fun assertParentCannotMutateAcademicData(actorRole: MedAsUserRole, attemptedAction: String) {
        if (actorRole == MedAsUserRole.PARENT) {
            throw SecurityException(
                "Parent/Guardian accounts are strictly read-only and cannot $attemptedAction."
            )
        }
    }

    private suspend fun requireActiveParentLink(parentUid: String, studentUid: String): ParentStudentLinkEntity {
        val link = parentDao.getLinkForPairSync(parentUid, studentUid)
        if (link == null || ParentStudentLinkStatus.fromCode(link.status) != ParentStudentLinkStatus.ACTIVE) {
            throw SecurityException(
                "Access denied: no active authorized guardian link exists for student $studentUid."
            )
        }
        return link
    }

    // =========================================================================
    // PROFILE & STUDENT REGISTRATION
    // =========================================================================

    suspend fun ensureParentProfile(
        parentUid: String,
        fullName: String,
        email: String,
        phoneNumber: String,
        authProvider: ParentAuthProvider,
        isContactVerified: Boolean
    ): Result<ParentProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val existing = parentDao.getParentProfileSync(parentUid)
            val resolvedName = fullName.trim().ifBlank { existing?.fullName ?: "Parent / Guardian" }
            val resolvedContact = when {
                email.isNotBlank() -> email.trim()
                phoneNumber.isNotBlank() -> phoneNumber.trim()
                else -> existing?.verifiedContact.orEmpty()
            }
            val activeCount = parentDao.countActiveLinksForParentSync(parentUid)
            val entity = ParentProfileEntity(
                parentUid = parentUid,
                fullName = resolvedName,
                email = email.trim(),
                phoneNumber = phoneNumber.trim(),
                verifiedContact = resolvedContact,
                authProvider = authProvider.name,
                isContactVerified = isContactVerified,
                activeLinkCount = activeCount,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now,
                synced = false
            )
            parentDao.upsertParentProfile(entity)
            pushParentProfileToCloud(entity)
            entity.toDomain()
        }
    }

    suspend fun registerOrSyncStudentProfile(
        studentUid: String,
        studentCode: String,
        fullName: String,
        email: String,
        collegeName: String = "",
        academicYearLabel: String = "MBBS",
        batchLabel: String = ""
    ): Result<StudentProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val existing = parentDao.getStudentProfileSync(studentUid)
            val cleanCode = studentCode.trim().ifBlank {
                existing?.studentCode?.ifBlank { generateStudentCode(studentUid) }
                    ?: generateStudentCode(studentUid)
            }
            val entity = StudentProfileEntity(
                studentUid = studentUid,
                studentCode = cleanCode,
                fullName = fullName.trim().ifBlank { existing?.fullName ?: "MBBS Student" },
                email = email.trim().ifBlank { existing?.email.orEmpty() },
                collegeName = collegeName.trim().ifBlank { existing?.collegeName.orEmpty() },
                academicYearLabel = academicYearLabel.trim().ifBlank { existing?.academicYearLabel ?: "MBBS" },
                batchLabel = batchLabel.trim().ifBlank { existing?.batchLabel.orEmpty() },
                isActive = true,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now,
                synced = false
            )
            parentDao.upsertStudentProfile(entity)
            pushStudentProfileToCloud(entity)
            entity.toDomain()
        }
    }

    fun observeActiveStudents(): Flow<List<StudentProfile>> =
        parentDao.observeActiveStudents().map { list -> list.map { it.toDomain() } }

    fun observeStudentProfile(studentUid: String): Flow<StudentProfile?> =
        parentDao.observeActiveStudents().map { list ->
            list.firstOrNull { it.studentUid == studentUid }?.toDomain()
        }

    fun observeParentProfile(parentUid: String): Flow<ParentProfile?> =
        parentDao.observeParentProfile(parentUid).map { it?.toDomain() }

    // =========================================================================
    // ADMIN: INVITATIONS, APPROVALS & REVOCATION
    // =========================================================================

    suspend fun createParentInvitation(
        isAdmin: Boolean,
        adminUid: String,
        adminEmail: String,
        studentUid: String,
        ttlHours: Int = 24
    ): Result<GeneratedParentInvitation> = withContext(Dispatchers.IO) {
        runCatching {
            requireAdmin(isAdmin, "Generate Parent Invitation")
            val student = parentDao.getStudentProfileSync(studentUid)
                ?: throw IllegalArgumentException("Student profile not found for UID $studentUid.")

            val now = System.currentTimeMillis()
            val clampedTtlHours = ttlHours.coerceIn(1, 168)
            val expiresAt = now + (clampedTtlHours * 3_600_000L)
            val plaintextCode = generateSecureInvitationCode()
            val codeHash = sha256Hex(normalizeCode(plaintextCode))
            val codeHint = "MEDP-••••-${plaintextCode.takeLast(4)}"
            val invitationId = "inv_${UUID.randomUUID().toString().replace("-", "").take(16)}"

            val entity = ParentInvitationEntity(
                invitationId = invitationId,
                studentUid = student.studentUid,
                studentCode = student.studentCode,
                studentName = student.fullName,
                codeHash = codeHash,
                codeHint = codeHint,
                status = ParentInvitationStatus.ACTIVE.name,
                singleUse = true,
                createdByAdminUid = adminUid,
                createdByAdminEmail = adminEmail,
                createdAtEpochMs = now,
                expiresAtEpochMs = expiresAt,
                synced = false
            )
            parentDao.upsertInvitation(entity)
            pushInvitationToCloud(entity, isNew = true)

            logAudit(
                action = "INVITATION_CREATED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = student.studentUid,
                invitationId = invitationId,
                details = "Generated single-use parent invitation $codeHint for ${student.fullName} (TTL ${clampedTtlHours}h)."
            )

            GeneratedParentInvitation(
                invitation = entity.toDomain(),
                plaintextCode = plaintextCode
            )
        }
    }

    suspend fun revokeParentInvitation(
        isAdmin: Boolean,
        adminUid: String,
        invitationId: String,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireAdmin(isAdmin, "Revoke Parent Invitation")
            val existing = parentDao.getInvitationByIdSync(invitationId)
                ?: throw IllegalArgumentException("Invitation not found.")
            if (ParentInvitationStatus.fromCode(existing.status) != ParentInvitationStatus.ACTIVE) {
                throw IllegalStateException("Only active invitations can be revoked.")
            }
            val cleanReason = reason.trim().ifBlank { "Revoked by Administrator" }
            val now = System.currentTimeMillis()
            val updated = existing.copy(
                status = ParentInvitationStatus.REVOKED.name,
                revokedByAdminUid = adminUid,
                revokedAtEpochMs = now,
                revokeReason = cleanReason,
                synced = false
            )
            parentDao.upsertInvitation(updated)
            pushInvitationToCloud(updated, isNew = false)
            logAudit(
                action = "INVITATION_REVOKED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = existing.studentUid,
                invitationId = invitationId,
                details = cleanReason
            )
        }
    }

    /**
     * Parent redeems a single-use cryptographic invitation code (works locally AND across devices via Firestore).
     * NEVER auto-approves; creates a PENDING link request requiring Admin verification.
     */
    suspend fun redeemInvitationCode(
        parentUid: String,
        parentName: String,
        parentVerifiedContact: String,
        parentAuthProvider: ParentAuthProvider,
        isContactVerified: Boolean,
        rawCode: String,
        relationship: ParentRelationship
    ): Result<ParentLinkRequest> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isContactVerified || parentVerifiedContact.isBlank()) {
                throw SecurityException("Verified email or phone authentication is required before linking a student.")
            }
            val normalized = normalizeCode(rawCode)
            if (normalized.length < 12) {
                throw IllegalArgumentException("Invalid invitation code format. Expected MEDP-XXXX-XXXX-XXXX.")
            }
            val hash = sha256Hex(normalized)
            val db = firestoreOrNull()

            // Look up locally first; if not present on this device (standard cross-device flow),
            // fetch from the non-enumerable Firestore lookup collection parent_invitation_codes/{codeHash}.
            var invitation = parentDao.getInvitationByCodeHashSync(hash)
            var fetchedFromCloud = false
            if (db != null) {
                val remoteSnap = runCatching {
                    db.collection("parent_invitation_codes").document(hash).get().await()
                }.getOrNull()
                if (remoteSnap != null && remoteSnap.exists()) {
                    val parsed = parseInvitationDoc(remoteSnap)
                    if (parsed != null) {
                        invitation = parsed
                        parentDao.upsertInvitation(parsed)
                        fetchedFromCloud = true
                    }
                }
            }
            if (invitation == null) {
                throw IllegalArgumentException(
                    "Invitation code not recognized or already invalid. Verify the code with your institution's Administrator."
                )
            }

            val now = System.currentTimeMillis()
            val currentStatus = ParentInvitationStatus.fromCode(invitation.status)
            if (currentStatus == ParentInvitationStatus.REVOKED) {
                throw IllegalStateException("This invitation code was revoked by the administrator.")
            }
            if (currentStatus == ParentInvitationStatus.REDEEMED) {
                throw IllegalStateException("This single-use invitation code has already been redeemed.")
            }
            if (now >= invitation.expiresAtEpochMs || currentStatus == ParentInvitationStatus.EXPIRED) {
                parentDao.upsertInvitation(invitation.copy(status = ParentInvitationStatus.EXPIRED.name, synced = false))
                throw IllegalStateException("This invitation code has expired. Request a new code from the administrator.")
            }

            // Prevent duplicate active link or duplicate pending request (local + cloud)
            val existingLink = parentDao.getLinkForPairSync(parentUid, invitation.studentUid)
            if (existingLink != null && ParentStudentLinkStatus.fromCode(existingLink.status) == ParentStudentLinkStatus.ACTIVE) {
                throw IllegalStateException("Your guardian account is already actively linked to ${invitation.studentName}.")
            }
            val existingPending = parentDao.getPendingRequestForPairSync(parentUid, invitation.studentUid)
            if (existingPending != null) {
                throw IllegalStateException("A verification request for ${invitation.studentName} is already pending administrator approval.")
            }

            if (db != null) {
                val remoteLink = runCatching {
                    db.collection("parent_student_links").document("${parentUid}_${invitation.studentUid}").get().await()
                }.getOrNull()
                if (remoteLink != null && remoteLink.exists() && remoteLink.getString("status") == ParentStudentLinkStatus.ACTIVE.name) {
                    throw IllegalStateException("Your guardian account is already actively linked to ${invitation.studentName}.")
                }
            }

            // Step 1: Consume single-use invitation immediately (atomically in Firestore when online)
            val redeemedInvitation = invitation.copy(
                status = ParentInvitationStatus.REDEEMED.name,
                redeemedByParentUid = parentUid,
                redeemedAtEpochMs = now,
                synced = false
            )

            var cloudRedeemSucceeded = false
            if (db != null && fetchedFromCloud) {
                // Must succeed in Firestore BEFORE creating parent_link_requests so Firestore Rules verify redemption
                db.collection("parent_invitation_codes").document(hash).update(
                    mapOf(
                        "status" to ParentInvitationStatus.REDEEMED.name,
                        "redeemedByParentUid" to parentUid,
                        "redeemedAtEpochMs" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                cloudRedeemSucceeded = true
            }
            parentDao.upsertInvitation(redeemedInvitation.copy(synced = cloudRedeemSucceeded))

            // Step 2: Create PENDING link request (Admin must approve)
            val requestId = "req_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val requestEntity = ParentLinkRequestEntity(
                requestId = requestId,
                invitationId = invitation.invitationId,
                invitationCodeHint = invitation.codeHint,
                parentUid = parentUid,
                parentName = parentName.trim().ifBlank { "Parent / Guardian" },
                parentVerifiedContact = parentVerifiedContact.trim(),
                parentAuthProvider = parentAuthProvider.name,
                studentUid = invitation.studentUid,
                studentCode = invitation.studentCode,
                studentName = invitation.studentName,
                relationship = relationship.name,
                status = ParentLinkRequestStatus.PENDING.name,
                requestedAtEpochMs = now,
                synced = false
            )
            parentDao.upsertLinkRequest(requestEntity)

            if (db != null) {
                pushLinkRequestToCloud(
                    entity = requestEntity,
                    isNew = true,
                    invitationCodeHash = hash
                )
            }

            logAudit(
                action = "LINK_REQUEST_SUBMITTED",
                actorUid = parentUid,
                actorRole = MedAsUserRole.PARENT,
                targetStudentUid = invitation.studentUid,
                targetParentUid = parentUid,
                invitationId = invitation.invitationId,
                requestId = requestId,
                details = "Redeemed ${invitation.codeHint} as ${relationship.displayLabel}; awaiting Admin approval."
            )

            requestEntity.toDomain()
        }
    }

    suspend fun reviewLinkRequest(
        isAdmin: Boolean,
        adminUid: String,
        adminEmail: String,
        requestId: String,
        approve: Boolean,
        reviewNotes: String = ""
    ): Result<ParentStudentLink?> = withContext(Dispatchers.IO) {
        runCatching {
            requireAdmin(isAdmin, "Review Parent Link Request")
            val request = parentDao.getLinkRequestByIdSync(requestId)
                ?: throw IllegalArgumentException("Link request not found.")
            if (ParentLinkRequestStatus.fromCode(request.status) != ParentLinkRequestStatus.PENDING) {
                throw IllegalStateException("This link request has already been reviewed.")
            }

            val now = System.currentTimeMillis()
            val newStatus = if (approve) ParentLinkRequestStatus.APPROVED else ParentLinkRequestStatus.REJECTED
            val updatedReq = request.copy(
                status = newStatus.name,
                reviewedAtEpochMs = now,
                reviewedByAdminUid = adminUid,
                reviewedByAdminEmail = adminEmail,
                reviewNotes = reviewNotes.trim(),
                synced = false
            )
            parentDao.upsertLinkRequest(updatedReq)
            pushLinkRequestToCloud(updatedReq, isNew = false)

            if (!approve) {
                logAudit(
                    action = "LINK_REQUEST_REJECTED",
                    actorUid = adminUid,
                    actorRole = MedAsUserRole.ADMIN,
                    targetStudentUid = request.studentUid,
                    targetParentUid = request.parentUid,
                    invitationId = request.invitationId,
                    requestId = requestId,
                    details = reviewNotes.trim().ifBlank { "Rejected by Administrator" }
                )
                return@runCatching null
            }

            // Create authoritative ACTIVE parent_student_links record (multiple guardians per student supported)
            val linkId = "${request.parentUid}_${request.studentUid}"
            val linkEntity = ParentStudentLinkEntity(
                linkId = linkId,
                parentUid = request.parentUid,
                parentName = request.parentName,
                parentVerifiedContact = request.parentVerifiedContact,
                studentUid = request.studentUid,
                studentCode = request.studentCode,
                studentName = request.studentName,
                relationship = request.relationship,
                status = ParentStudentLinkStatus.ACTIVE.name,
                approvedByAdminUid = adminUid,
                approvedAtEpochMs = now,
                sourceInvitationId = request.invitationId,
                sourceRequestId = request.requestId,
                revokedByAdminUid = null,
                revokedAtEpochMs = null,
                revokeReason = "",
                synced = false
            )
            parentDao.upsertLink(linkEntity)
            val activeCount = parentDao.countActiveLinksForParentSync(request.parentUid)
            parentDao.updateParentActiveLinkCount(request.parentUid, activeCount, now)
            // Keep parent_invitations record in sync as REDEEMED on admin side too
            parentDao.getInvitationByIdSync(request.invitationId)?.let { inv ->
                if (ParentInvitationStatus.fromCode(inv.status) == ParentInvitationStatus.ACTIVE) {
                    val syncedInv = inv.copy(
                        status = ParentInvitationStatus.REDEEMED.name,
                        redeemedByParentUid = request.parentUid,
                        redeemedAtEpochMs = request.requestedAtEpochMs,
                        synced = false
                    )
                    parentDao.upsertInvitation(syncedInv)
                    pushInvitationToCloud(syncedInv, isNew = false)
                }
            }
            pushLinkToCloud(linkEntity, isNew = true)
            syncParentActiveLinkCountToCloud(
                parentUid = request.parentUid,
                parentName = request.parentName,
                parentContact = request.parentVerifiedContact,
                activeCount = activeCount
            )

            logAudit(
                action = "LINK_APPROVED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = request.studentUid,
                targetParentUid = request.parentUid,
                invitationId = request.invitationId,
                requestId = requestId,
                linkId = linkId,
                details = "Approved ${request.relationship} access for ${request.parentName} to ${request.studentName}."
            )

            linkEntity.toDomain()
        }
    }

    suspend fun revokeParentLink(
        isAdmin: Boolean,
        adminUid: String,
        linkId: String,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireAdmin(isAdmin, "Revoke Parent Access Link")
            val existing = parentDao.getLinkByIdSync(linkId)
                ?: throw IllegalArgumentException("Parent-student link not found.")
            if (ParentStudentLinkStatus.fromCode(existing.status) == ParentStudentLinkStatus.REVOKED) {
                return@runCatching
            }
            val cleanReason = reason.trim().ifBlank { "Access revoked by Administrator" }
            val now = System.currentTimeMillis()
            val updated = existing.copy(
                status = ParentStudentLinkStatus.REVOKED.name,
                revokedByAdminUid = adminUid,
                revokedAtEpochMs = now,
                revokeReason = cleanReason,
                synced = false
            )
            parentDao.upsertLink(updated)
            val activeCount = parentDao.countActiveLinksForParentSync(existing.parentUid)
            parentDao.updateParentActiveLinkCount(existing.parentUid, activeCount, now)
            pushLinkToCloud(updated, isNew = false)
            syncParentActiveLinkCountToCloud(
                parentUid = existing.parentUid,
                parentName = existing.parentName,
                parentContact = existing.parentVerifiedContact,
                activeCount = activeCount
            )

            logAudit(
                action = "LINK_REVOKED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = existing.studentUid,
                targetParentUid = existing.parentUid,
                linkId = linkId,
                details = cleanReason
            )
        }
    }

    fun observeAllInvitations(): Flow<List<ParentInvitation>> =
        parentDao.observeAllInvitations().map { list -> list.map { it.toDomain() } }

    fun observeAllLinkRequests(): Flow<List<ParentLinkRequest>> =
        parentDao.observeAllLinkRequests().map { list -> list.map { it.toDomain() } }

    fun observeLinkRequestsForParent(parentUid: String): Flow<List<ParentLinkRequest>> =
        parentDao.observeLinkRequestsForParent(parentUid).map { list -> list.map { it.toDomain() } }

    fun observeAllLinks(): Flow<List<ParentStudentLink>> =
        parentDao.observeAllLinks().map { list -> list.map { it.toDomain() } }

    fun observeActiveLinksForParent(parentUid: String): Flow<List<ParentStudentLink>> =
        parentDao.observeActiveLinksForParent(parentUid).map { list -> list.map { it.toDomain() } }

    fun observeLinksForStudent(studentUid: String): Flow<List<ParentStudentLink>> =
        parentDao.observeLinksForStudent(studentUid).map { list -> list.map { it.toDomain() } }

    fun observeRecentAuditLogs(limit: Int = 150): Flow<List<AccessAuditLogEntry>> =
        parentDao.observeRecentAuditLogs(limit).map { list -> list.map { it.toDomain() } }

    // =========================================================================
    // PARENT NOTIFICATION PREFERENCES
    // =========================================================================

    fun observeNotificationPreferences(parentUid: String): Flow<ParentNotificationPreferences> =
        parentDao.observeNotificationPrefs(parentUid).map { entity ->
            entity?.toDomain() ?: ParentNotificationPreferences(parentUid = parentUid)
        }

    suspend fun saveNotificationPreferences(prefs: ParentNotificationPreferences): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val entity = ParentNotificationPrefsEntity(
                    parentUid = prefs.parentUid,
                    dailyScheduleCompleted = prefs.dailyScheduleCompleted,
                    dailyTestSubmitted = prefs.dailyTestSubmitted,
                    formalExamCompleted = prefs.formalExamCompleted,
                    resultsPublished = prefs.resultsPublished,
                    missedTests = prefs.missedTests,
                    overdueTopics = prefs.overdueTopics,
                    weeklyReportAvailable = prefs.weeklyReportAvailable,
                    updatedAtEpochMs = now,
                    synced = false
                )
                parentDao.upsertNotificationPrefs(entity)
                pushNotificationPrefsToCloud(entity)
            }
        }

    // =========================================================================
    // PARENT–ADMIN SECURE COMMUNICATION
    // =========================================================================

    fun observeMessagesForParentAndStudent(
        parentUid: String,
        studentUid: String
    ): Flow<List<ParentAdminMessage>> = combine(
        parentDao.observeActiveLinksForParent(parentUid),
        parentDao.observeMessagesForParentAndStudent(parentUid, studentUid)
    ) { activeLinks, messages ->
        val isAuthorized = activeLinks.any { it.studentUid == studentUid && it.status == ParentStudentLinkStatus.ACTIVE.name }
        if (!isAuthorized) emptyList() else messages.map { it.toDomain() }
    }

    fun observeAllParentAdminMessages(): Flow<List<ParentAdminMessage>> =
        parentDao.observeAllParentAdminMessages().map { list -> list.map { it.toDomain() } }

    suspend fun sendParentMessageToAdmin(
        parentUid: String,
        studentUid: String,
        subject: String,
        body: String
    ): Result<ParentAdminMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val link = requireActiveParentLink(parentUid, studentUid)
            val cleanBody = body.trim()
            if (cleanBody.isEmpty()) {
                throw IllegalArgumentException("Please enter a message before sending.")
            }
            val now = System.currentTimeMillis()
            val messageId = "pmsg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val threadId = "${parentUid}_${studentUid}"
            val entity = ParentAdminMessageEntity(
                messageId = messageId,
                threadId = threadId,
                parentUid = parentUid,
                parentName = link.parentName,
                studentUid = studentUid,
                studentName = link.studentName,
                senderUid = parentUid,
                senderRole = MedAsUserRole.PARENT.name,
                senderName = link.parentName,
                subject = subject.trim().ifBlank { "Academic Inquiry — ${link.studentName}" },
                body = cleanBody,
                createdAtEpochMs = now,
                isReadByAdmin = false,
                isReadByParent = true,
                synced = false
            )
            parentDao.upsertMessage(entity)
            pushMessageToCloud(entity)
            logAudit(
                action = "PARENT_MESSAGE_SENT",
                actorUid = parentUid,
                actorRole = MedAsUserRole.PARENT,
                targetStudentUid = studentUid,
                targetParentUid = parentUid,
                linkId = link.linkId,
                details = "Sent academic inquiry: ${entity.subject}"
            )
            entity.toDomain()
        }
    }

    suspend fun sendAdminReplyToParent(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        parentUid: String,
        studentUid: String,
        subject: String,
        body: String
    ): Result<ParentAdminMessage> = withContext(Dispatchers.IO) {
        runCatching {
            requireAdmin(isAdmin, "Reply to Parent Message")
            val link = parentDao.getLinkForPairSync(parentUid, studentUid)
                ?: throw IllegalArgumentException("No guardian link found for this thread.")
            val cleanBody = body.trim()
            if (cleanBody.isEmpty()) {
                throw IllegalArgumentException("Reply message cannot be empty.")
            }
            val now = System.currentTimeMillis()
            val messageId = "amsg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val threadId = "${parentUid}_${studentUid}"
            val entity = ParentAdminMessageEntity(
                messageId = messageId,
                threadId = threadId,
                parentUid = parentUid,
                parentName = link.parentName,
                studentUid = studentUid,
                studentName = link.studentName,
                senderUid = adminUid,
                senderRole = MedAsUserRole.ADMIN.name,
                senderName = adminName.trim().ifBlank { "Academic Administrator" },
                subject = subject.trim().ifBlank { "Re: Academic Update — ${link.studentName}" },
                body = cleanBody,
                createdAtEpochMs = now,
                isReadByAdmin = true,
                isReadByParent = false,
                synced = false
            )
            parentDao.upsertMessage(entity)
            parentDao.markParentMessagesReadByAdmin(threadId)
            pushMessageToCloud(entity)
            logAudit(
                action = "ADMIN_MESSAGE_REPLIED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = studentUid,
                targetParentUid = parentUid,
                linkId = link.linkId,
                details = "Administrator responded to guardian message."
            )
            entity.toDomain()
        }
    }

    suspend fun markAdminRepliesRead(parentUid: String, studentUid: String) = withContext(Dispatchers.IO) {
        parentDao.markAdminRepliesReadByParent(parentUid, studentUid)
    }

    // =========================================================================
    // STRICT READ-ONLY PARENT MONITORING SNAPSHOT, ANALYTICS & WEEKLY REPORT
    // =========================================================================

    /**
     * Authoritative read-only academic report for a single linked student.
     * Enforces ACTIVE parent-student link verification; throws SecurityException if unlinked or revoked.
     */
    suspend fun getAuthorizedMonitoringSnapshot(
        parentUid: String,
        studentUid: String,
        todayEpochDay: Long = AcademicDateUtils.todayEpochDay()
    ): Result<ParentMonitoringSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val linkEntity = requireActiveParentLink(parentUid, studentUid)
            val studentProfile = parentDao.getStudentProfileSync(studentUid)?.toDomain()
                ?: StudentProfile(
                    studentUid = studentUid,
                    studentCode = linkEntity.studentCode,
                    fullName = linkEntity.studentName
                )
            val allTopics = academicDao.getAllScheduleTopicsSync().map { it.toDomain() }
            val allDailyTests = academicDao.getAllDailyTestsSync()
            val allFormalExams = academicDao.getAllFormalExamsSync()
            val studentSubmissions = academicDao.getAllSubmissionsSync()
                .filter { it.studentUid == studentUid }
                .map { it.toDomain() }
            val prefs = parentDao.getNotificationPrefsSync(parentUid)?.toDomain()
                ?: ParentNotificationPreferences(parentUid = parentUid)
            val messages = parentDao.getMessagesForParentAndStudentSync(parentUid, studentUid)

            buildMonitoringSnapshot(
                link = linkEntity.toDomain(),
                studentProfile = studentProfile,
                allScheduleTopics = allTopics,
                allDailyTestDays = allDailyTests.map { it.scheduledDateEpochDay to it.title },
                allFormalExams = allFormalExams,
                studentSubmissions = studentSubmissions,
                prefs = prefs,
                unreadAdminReplies = messages.count { it.senderRole == MedAsUserRole.ADMIN.name && !it.isReadByParent },
                todayEpochDay = todayEpochDay
            )
        }
    }

    fun observeAuthorizedMonitoringSnapshot(
        parentUid: String,
        studentUid: String,
        todayEpochDay: Long = AcademicDateUtils.todayEpochDay()
    ): Flow<ParentMonitoringSnapshot?> {
        val coreFlow = combine(
            parentDao.observeActiveLinksForParent(parentUid),
            academicDao.observeAllScheduleTopics(),
            academicDao.observeAllDailyTests(),
            academicDao.observeAllFormalExams(),
            academicDao.observeSubmissionsForStudent(studentUid)
        ) { activeLinks, topics, dailyTests, formalExams, submissions ->
            val link = activeLinks.firstOrNull {
                it.studentUid == studentUid && it.status == ParentStudentLinkStatus.ACTIVE.name
            }
            CoreMonitoringBundle(link, topics, dailyTests, formalExams, submissions)
        }

        return combine(
            coreFlow,
            parentDao.observeNotificationPrefs(parentUid),
            parentDao.observeMessagesForParentAndStudent(parentUid, studentUid)
        ) { bundle, prefsEntity, messages ->
            val linkEntity = bundle.link ?: return@combine null
            val profile = parentDao.getStudentProfileSync(studentUid)?.toDomain()
                ?: StudentProfile(
                    studentUid = studentUid,
                    studentCode = linkEntity.studentCode,
                    fullName = linkEntity.studentName
                )
            val prefs = prefsEntity?.toDomain() ?: ParentNotificationPreferences(parentUid = parentUid)
            val unreadAdmin = messages.count { it.senderRole == MedAsUserRole.ADMIN.name && !it.isReadByParent }

            buildMonitoringSnapshot(
                link = linkEntity.toDomain(),
                studentProfile = profile,
                allScheduleTopics = bundle.topics.map { it.toDomain() },
                allDailyTestDays = bundle.dailyTests.map { it.scheduledDateEpochDay to it.title },
                allFormalExams = bundle.formalExams,
                studentSubmissions = bundle.submissions.map { it.toDomain() },
                prefs = prefs,
                unreadAdminReplies = unreadAdmin,
                todayEpochDay = todayEpochDay
            )
        }
    }

    private fun buildMonitoringSnapshot(
        link: ParentStudentLink,
        studentProfile: StudentProfile,
        allScheduleTopics: List<DailyScheduleTopic>,
        allDailyTestDays: List<Pair<Long, String>>,
        allFormalExams: List<FormalExaminationEntity>,
        studentSubmissions: List<AssessmentSubmission>,
        prefs: ParentNotificationPreferences,
        unreadAdminReplies: Int,
        todayEpochDay: Long
    ): ParentMonitoringSnapshot {
        val now = System.currentTimeMillis()
        // Strictly scope schedule topics to ALL or this specific linked student
        val scopedTopics = allScheduleTopics.filter {
            it.assignedStudentUid == "ALL" || it.assignedStudentUid == link.studentUid
        }
        val todayTopics = scopedTopics
            .filter { it.scheduledDateEpochDay == todayEpochDay }
            .sortedBy { it.orderIndex }

        val pendingAndOverdueTopics = scopedTopics
            .filter { it.effectiveStatus(todayEpochDay) != ScheduleTopicStatus.COMPLETED && it.scheduledDateEpochDay <= todayEpochDay }
            .sortedBy { it.scheduledDateEpochDay }

        val recentScheduleTopics = scopedTopics
            .filter { it.scheduledDateEpochDay in (todayEpochDay - 29)..(todayEpochDay + 7) }
            .sortedWith(compareByDescending<DailyScheduleTopic> { it.scheduledDateEpochDay }.thenBy { it.orderIndex })

        // STRICT SECURITY: Parents can ONLY view PUBLISHED, admin-approved results.
        // Never expose IN_PROGRESS drafts, draft marks, or unpublished AI evaluations to parents.
        val visibleSubmissions = studentSubmissions
            .filter { it.isPublishedToStudent && it.status == SubmissionWorkflowStatus.PUBLISHED }
            .sortedByDescending { it.submittedAtEpochMs ?: it.startedAtEpochMs }

        val assessmentRecords = visibleSubmissions.map { sub -> sub.toParentAssessmentRecord() }
        val dailyTestRecords = assessmentRecords.filter { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST }
        val formalExamRecords = assessmentRecords.filter { it.assessmentKind == AssessmentKind.FORMAL_EXAM }

        val upcomingFormalExams = allFormalExams
            .mapNotNull { entity ->
                val lc = FormalExamLifecycle.fromRaw(entity.lifecycleState)
                if (lc == FormalExamLifecycle.DRAFT) return@mapNotNull null
                ParentFormalExamNotice(
                    examId = entity.id,
                    title = entity.title,
                    subjectName = entity.subjectName,
                    examDateEpochDay = entity.examDateEpochDay,
                    maxMarks = entity.maxMarks,
                    lifecycleState = lc
                )
            }
            .sortedBy { it.examDateEpochDay }

        // Subject-wise progress & score trends (explicitly separating Approved vs AI Provisional)
        val allSubjects = (scopedTopics.map { it.subjectName } + assessmentRecords.map { it.subjectName })
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val subjectProgressList = allSubjects.map { subject ->
            val subjTopics = scopedTopics.filter { it.subjectName.equals(subject, ignoreCase = true) }
            val completedCount = subjTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
            val overdueCount = subjTopics.count { it.effectiveStatus(todayEpochDay) == ScheduleTopicStatus.OVERDUE }
            val pendingCount = subjTopics.count {
                val eff = it.effectiveStatus(todayEpochDay)
                eff == ScheduleTopicStatus.NOT_STARTED || eff == ScheduleTopicStatus.IN_PROGRESS
            }
            val completionPct = if (subjTopics.isNotEmpty()) {
                ((completedCount * 100.0) / subjTopics.size).roundToInt()
            } else 0

            val subjRecords = assessmentRecords.filter { it.subjectName.equals(subject, ignoreCase = true) }
            val approvedPercents = subjRecords
                .filter { it.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED && it.effectivePercentage != null }
                .mapNotNull { it.effectivePercentage }
            val provisionalPercents = subjRecords
                .filter { it.markStatus == ParentMarkStatus.AI_PROVISIONAL_PENDING_REVIEW && it.effectivePercentage != null }
                .mapNotNull { it.effectivePercentage }

            val chronologicalScores = subjRecords
                .sortedBy { it.scheduledDateEpochDay }
                .mapNotNull { it.effectivePercentage }
            val trendDelta = if (chronologicalScores.size >= 2) {
                chronologicalScores.last() - chronologicalScores.first()
            } else null

            ParentSubjectProgress(
                subjectName = subject,
                totalTopics = subjTopics.size,
                completedTopics = completedCount,
                overdueTopics = overdueCount,
                pendingTopics = pendingCount,
                completionPercent = completionPct,
                averageApprovedPercent = approvedPercents.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
                averageAiProvisionalPercent = provisionalPercents.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
                recentScoreTrend = chronologicalScores.takeLast(6),
                trendDeltaPercent = trendDelta
            )
        }

        // Daily activity timeline (last 7 days)
        val weekStartDay = todayEpochDay - 6
        val dailyActivityPoints = (weekStartDay..todayEpochDay).map { day ->
            val dayTopics = scopedTopics.filter { it.scheduledDateEpochDay == day }
            val dayCompleted = dayTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
            val dayTestRecord = dailyTestRecords.firstOrNull { it.scheduledDateEpochDay == day }
            ParentDailyActivityPoint(
                epochDay = day,
                dateLabel = AcademicDateUtils.formatEpochDay(day, "EEE dd"),
                assignedTopics = dayTopics.size,
                completedTopics = dayCompleted,
                dailyTestParticipated = dayTestRecord != null,
                scorePercent = dayTestRecord?.effectivePercentage,
                isApprovedScore = dayTestRecord?.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED
            )
        }

        // Approved vs AI Provisional averages
        val approvedAll = assessmentRecords.filter { it.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED }
        val provisionalAll = assessmentRecords.filter { it.markStatus == ParentMarkStatus.AI_PROVISIONAL_PENDING_REVIEW }

        val overallApprovedAvg = approvedAll.mapNotNull { it.effectivePercentage }
            .takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val overallProvisionalAvg = provisionalAll.mapNotNull { it.effectivePercentage }
            .takeIf { it.isNotEmpty() }?.average()?.roundToInt()

        // Weekly vs Previous Week comparison
        val thisWeekRecords = assessmentRecords.filter { it.scheduledDateEpochDay in weekStartDay..todayEpochDay }
        val prevWeekRecords = assessmentRecords.filter { it.scheduledDateEpochDay in (weekStartDay - 7) until weekStartDay }

        val thisWeekApprovedAvg = thisWeekRecords
            .filter { it.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED }
            .mapNotNull { it.effectivePercentage }
            .takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val thisWeekProvisionalAvg = thisWeekRecords
            .filter { it.markStatus == ParentMarkStatus.AI_PROVISIONAL_PENDING_REVIEW }
            .mapNotNull { it.effectivePercentage }
            .takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val thisWeekAnyAvg = thisWeekApprovedAvg ?: thisWeekProvisionalAvg

        val prevWeekAnyAvg = prevWeekRecords
            .mapNotNull { it.effectivePercentage }
            .takeIf { it.isNotEmpty() }?.average()?.roundToInt()

        val improvementDelta = if (thisWeekAnyAvg != null && prevWeekAnyAvg != null) {
            thisWeekAnyAvg - prevWeekAnyAvg
        } else null

        // Weak topics & repeated mistakes from real overdue topics and evaluation missingPoints
        val weakTopics = buildList {
            scopedTopics
                .filter { it.effectiveStatus(todayEpochDay) == ScheduleTopicStatus.OVERDUE }
                .take(5)
                .forEach { add("${it.subjectName}: ${it.topicTitle} (Overdue)") }
            assessmentRecords
                .filter { (it.effectivePercentage ?: 100) < 60 }
                .take(5)
                .forEach { rec ->
                    val tag = if (rec.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED) "Approved" else "AI Provisional"
                    add("${rec.subjectName}: ${rec.assessmentTitle} (${rec.effectivePercentage}% $tag)")
                }
        }.distinct()

        val mistakeCounts = mutableMapOf<String, Int>()
        assessmentRecords.forEach { rec ->
            rec.missingPoints.forEach { point ->
                val cleaned = point.trim()
                if (cleaned.length >= 4) {
                    mistakeCounts[cleaned] = (mistakeCounts[cleaned] ?: 0) + 1
                }
            }
        }
        val repeatedMistakes = mistakeCounts.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (point, count) -> if (count > 1) "$point (repeated ${count}x)" else point }

        val totalTopicsCount = scopedTopics.size
        val totalCompletedCount = scopedTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
        val syllabusCompletionPct = if (totalTopicsCount > 0) {
            ((totalCompletedCount * 100.0) / totalTopicsCount).roundToInt()
        } else 0

        // Exam readiness indicator (weighted: 45% syllabus completion + 40% assessment avg + 15% test participation)
        val pastScheduledDailyTests = allDailyTestDays.filter { it.first <= todayEpochDay }
        val submittedDailyTestDays = dailyTestRecords.map { it.scheduledDateEpochDay }.toSet()
        val missedDailyTests = pastScheduledDailyTests.filter { it.first !in submittedDailyTestDays }

        val missedFormalExams = allFormalExams.filter { exam ->
            val lc = FormalExamLifecycle.fromRaw(exam.lifecycleState)
            lc != FormalExamLifecycle.DRAFT &&
                lc != FormalExamLifecycle.CANCELLED &&
                exam.windowEndEpochMs < now &&
                formalExamRecords.none { it.assessmentTitle == exam.title || it.scheduledDateEpochDay == exam.examDateEpochDay }
        }

        val participationRatioPct = if (pastScheduledDailyTests.isNotEmpty()) {
            val done = pastScheduledDailyTests.count { it.first in submittedDailyTestDays }
            ((done * 100.0) / pastScheduledDailyTests.size).roundToInt()
        } else if (dailyTestRecords.isNotEmpty()) 100 else 0

        val scoreBasis = overallApprovedAvg ?: overallProvisionalAvg ?: syllabusCompletionPct
        val examReadinessScore = (
            (syllabusCompletionPct * 0.45) +
                (scoreBasis * 0.40) +
                (participationRatioPct * 0.15)
            ).roundToInt().coerceIn(0, 100)

        val examReadinessLabel = when {
            examReadinessScore >= 80 -> "Exam Ready"
            examReadinessScore >= 60 -> "On Track"
            examReadinessScore >= 40 -> "Needs Reinforcement"
            else -> "At Risk — Action Needed"
        }

        val analytics = ParentAnalyticsSnapshot(
            dailyActivityPoints = dailyActivityPoints,
            subjectProgressList = subjectProgressList,
            averageApprovedPercent = overallApprovedAvg,
            averageAiProvisionalPercent = overallProvisionalAvg,
            improvementDeltaPercent = improvementDelta,
            weakTopics = weakTopics,
            repeatedMistakes = repeatedMistakes,
            syllabusCompletionPercent = syllabusCompletionPct,
            examReadinessScore = examReadinessScore,
            examReadinessLabel = examReadinessLabel,
            approvedAssessmentsCount = approvedAll.size,
            aiProvisionalAssessmentsCount = provisionalAll.size
        )

        // Weekly Report (last 7 days)
        val weekTopics = scopedTopics.filter { it.scheduledDateEpochDay in weekStartDay..todayEpochDay }
        val weekCompleted = weekTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
        val weekOverdue = weekTopics.filter { it.effectiveStatus(todayEpochDay) == ScheduleTopicStatus.OVERDUE }
        val weekMissedDailyTests = missedDailyTests.count { it.first in weekStartDay..todayEpochDay }
        val weekMissedFormal = missedFormalExams.count { it.examDateEpochDay in weekStartDay..todayEpochDay }

        val recommendedRevisionAreas = buildList {
            subjectProgressList
                .filter { (it.averageApprovedPercent ?: it.averageAiProvisionalPercent ?: 100) < 65 || it.overdueTopics > 0 }
                .take(4)
                .forEach { subj ->
                    val scoreNote = subj.averageApprovedPercent?.let { "approved avg $it%" }
                        ?: subj.averageAiProvisionalPercent?.let { "AI provisional avg $it%" }
                        ?: "${subj.completionPercent}% syllabus complete"
                    add("Prioritize ${subj.subjectName} revision ($scoreNote; ${subj.overdueTopics} overdue topic(s)).")
                }
            if (weekMissedDailyTests > 0) {
                add("Complete $weekMissedDailyTests missed daily theory test(s) to maintain writing consistency.")
            }
            if (repeatedMistakes.isNotEmpty()) {
                add("Address recurring rubric gap: ${repeatedMistakes.first()}")
            }
            if (isEmpty()) {
                add("Maintain current daily study schedule and continue practicing timed theory tests.")
            }
        }

        val weekLabel = "${AcademicDateUtils.formatEpochDay(weekStartDay, "dd MMM")} – ${AcademicDateUtils.formatEpochDay(todayEpochDay, "dd MMM yyyy")}"
        val weeklyReport = ParentWeeklyReportDetail(
            studentName = studentProfile.fullName,
            studentCode = studentProfile.studentCode,
            guardianName = link.parentName,
            guardianRelationship = link.relationship.displayLabel,
            weekLabel = weekLabel,
            startEpochDay = weekStartDay,
            endEpochDay = todayEpochDay,
            assignedTopicsCount = weekTopics.size,
            completedTopicsCount = weekCompleted,
            overdueTopicsCount = weekOverdue.size,
            missedTopicsTitles = weekOverdue.map { "${it.subjectName}: ${it.topicTitle}" },
            missedTestsCount = weekMissedDailyTests + weekMissedFormal,
            dailyTestsParticipated = thisWeekRecords.count { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST },
            formalExamsParticipated = thisWeekRecords.count { it.assessmentKind == AssessmentKind.FORMAL_EXAM },
            averageApprovedScorePercent = thisWeekApprovedAvg,
            averageAiProvisionalScorePercent = thisWeekProvisionalAvg,
            previousWeekAveragePercent = prevWeekAnyAvg,
            improvementDeltaPercent = improvementDelta,
            subjectPerformance = subjectProgressList,
            weakTopics = weakTopics,
            repeatedMistakes = repeatedMistakes,
            examReadinessScore = examReadinessScore,
            examReadinessLabel = examReadinessLabel,
            recommendedRevisionAreas = recommendedRevisionAreas,
            generatedAtEpochMs = now
        )

        // Monthly Summary (last 30 days)
        val monthStartDay = todayEpochDay - 29
        val monthTopics = scopedTopics.filter { it.scheduledDateEpochDay in monthStartDay..todayEpochDay }
        val monthCompleted = monthTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
        val monthPublished = assessmentRecords.filter {
            it.scheduledDateEpochDay in monthStartDay..todayEpochDay &&
                it.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED
        }
        val monthlySummary = ParentPeriodProgressSummary(
            periodLabel = "Last 30 Days",
            daysWindow = 30,
            scheduledTopicsCount = monthTopics.size,
            completedTopicsCount = monthCompleted,
            topicCompletionPercent = if (monthTopics.isNotEmpty()) ((monthCompleted * 100.0) / monthTopics.size).roundToInt() else 0,
            publishedDailyTestsCount = monthPublished.count { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST },
            publishedFormalExamsCount = monthPublished.count { it.assessmentKind == AssessmentKind.FORMAL_EXAM },
            averagePublishedScorePercent = monthPublished.mapNotNull { it.effectivePercentage }
                .takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        )

        // Categorized Notifications filtered by guardian's configurable preferences
        val notifications = buildCategorizedNotifications(
            studentName = studentProfile.fullName,
            todayTopics = todayTopics,
            overdueTopics = scopedTopics.filter { it.effectiveStatus(todayEpochDay) == ScheduleTopicStatus.OVERDUE },
            dailyTestRecords = dailyTestRecords,
            formalExamRecords = formalExamRecords,
            missedDailyTests = missedDailyTests,
            missedFormalExams = missedFormalExams,
            weeklyReport = weeklyReport,
            prefs = prefs,
            nowMs = now
        )

        return ParentMonitoringSnapshot(
            link = link,
            studentProfile = studentProfile,
            todayTopics = todayTopics,
            pendingAndOverdueTopics = pendingAndOverdueTopics,
            recentScheduleTopics = recentScheduleTopics,
            scheduledDailyTestsCount = pastScheduledDailyTests.size,
            dailyTestParticipationCount = dailyTestRecords.size,
            dailyTestRecords = dailyTestRecords,
            formalExamRecords = formalExamRecords,
            upcomingFormalExams = upcomingFormalExams,
            analytics = analytics,
            weeklyReport = weeklyReport,
            monthlySummary = monthlySummary,
            notifications = notifications,
            unreadAdminRepliesCount = unreadAdminReplies,
            generatedAtEpochMs = now
        )
    }

    private fun buildCategorizedNotifications(
        studentName: String,
        todayTopics: List<DailyScheduleTopic>,
        overdueTopics: List<DailyScheduleTopic>,
        dailyTestRecords: List<ParentAssessmentRecord>,
        formalExamRecords: List<ParentAssessmentRecord>,
        missedDailyTests: List<Pair<Long, String>>,
        missedFormalExams: List<FormalExaminationEntity>,
        weeklyReport: ParentWeeklyReportDetail,
        prefs: ParentNotificationPreferences,
        nowMs: Long
    ): List<ParentAcademicNotification> {
        val alerts = mutableListOf<ParentAcademicNotification>()

        // 1. Daily schedule completion
        if (prefs.isEnabled(ParentNotificationCategory.DAILY_SCHEDULE_COMPLETED) &&
            todayTopics.isNotEmpty() &&
            todayTopics.all { it.status == ScheduleTopicStatus.COMPLETED }
        ) {
            val latestComplete = todayTopics.mapNotNull { it.completedAtEpochMs }.maxOrNull() ?: nowMs
            alerts += ParentAcademicNotification(
                id = "notif_sched_done_${todayTopics.first().scheduledDateEpochDay}",
                title = "Daily Schedule Completed",
                message = "$studentName completed all ${todayTopics.size} assigned study topic(s) for today.",
                category = ParentNotificationCategory.DAILY_SCHEDULE_COMPLETED.name,
                timestampEpochMs = latestComplete
            )
        }

        // 2. Daily test submission
        if (prefs.isEnabled(ParentNotificationCategory.DAILY_TEST_SUBMITTED)) {
            dailyTestRecords.take(3).forEach { rec ->
                val markTag = when (rec.markStatus) {
                    ParentMarkStatus.ADMIN_APPROVED_PUBLISHED ->
                        "Admin-Approved: ${formatScore(rec.finalApprovedMarks)}/${rec.maxMarks}"
                    ParentMarkStatus.AI_PROVISIONAL_PENDING_REVIEW,
                    ParentMarkStatus.SUBMITTED_UNDER_EVALUATION ->
                        "Submitted • Pending Admin Review & Publication"
                }
                alerts += ParentAcademicNotification(
                    id = "notif_daily_sub_${rec.submissionId}",
                    title = "Daily Theory Test Submitted",
                    message = "${rec.assessmentTitle} (${rec.subjectName}) • $markTag",
                    category = ParentNotificationCategory.DAILY_TEST_SUBMITTED.name,
                    timestampEpochMs = rec.submittedAtEpochMs ?: nowMs
                )
            }
        }

        // 3. Formal examination completion
        if (prefs.isEnabled(ParentNotificationCategory.FORMAL_EXAM_COMPLETED)) {
            formalExamRecords.take(3).forEach { rec ->
                alerts += ParentAcademicNotification(
                    id = "notif_formal_done_${rec.submissionId}",
                    title = "Formal Examination Completed",
                    message = "$studentName submitted ${rec.assessmentTitle} (${rec.subjectName}) — ${rec.markStatus.displayLabel}.",
                    category = ParentNotificationCategory.FORMAL_EXAM_COMPLETED.name,
                    timestampEpochMs = rec.submittedAtEpochMs ?: nowMs
                )
            }
        }

        // 4. Published examination results (Admin Approved)
        if (prefs.isEnabled(ParentNotificationCategory.RESULTS_PUBLISHED)) {
            (formalExamRecords + dailyTestRecords)
                .filter { it.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED }
                .take(4)
                .forEach { rec ->
                    alerts += ParentAcademicNotification(
                        id = "notif_published_${rec.submissionId}",
                        title = "Official Result Published",
                        message = "${rec.assessmentTitle}: ${formatScore(rec.finalApprovedMarks)}/${rec.maxMarks} (${rec.effectivePercentage ?: 0}%) — Admin Approved.",
                        category = ParentNotificationCategory.RESULTS_PUBLISHED.name,
                        timestampEpochMs = rec.submittedAtEpochMs ?: nowMs
                    )
                }
        }

        // 5. Missed tests
        if (prefs.isEnabled(ParentNotificationCategory.MISSED_TESTS)) {
            missedDailyTests.take(3).forEach { (epochDay, title) ->
                alerts += ParentAcademicNotification(
                    id = "notif_missed_daily_$epochDay",
                    title = "Missed Daily Theory Test",
                    message = "$title (${AcademicDateUtils.formatEpochDay(epochDay, "dd MMM")}) was not submitted.",
                    category = ParentNotificationCategory.MISSED_TESTS.name,
                    timestampEpochMs = AcademicDateUtils.epochDayToStartMs(epochDay)
                )
            }
            missedFormalExams.take(3).forEach { exam ->
                alerts += ParentAcademicNotification(
                    id = "notif_missed_formal_${exam.id}",
                    title = "Missed Formal Examination",
                    message = "${exam.title} (${exam.subjectName}) closed without a submission.",
                    category = ParentNotificationCategory.MISSED_TESTS.name,
                    timestampEpochMs = exam.windowEndEpochMs
                )
            }
        }

        // 6. Overdue topics
        if (prefs.isEnabled(ParentNotificationCategory.OVERDUE_TOPICS) && overdueTopics.isNotEmpty()) {
            val sample = overdueTopics.take(2).joinToString(", ") { it.topicTitle }
            alerts += ParentAcademicNotification(
                id = "notif_overdue_${overdueTopics.size}",
                title = "${overdueTopics.size} Overdue Academic Topic(s)",
                message = "Pending past scheduled date: $sample${if (overdueTopics.size > 2) " +${overdueTopics.size - 2} more" else ""}.",
                category = ParentNotificationCategory.OVERDUE_TOPICS.name,
                timestampEpochMs = nowMs
            )
        }

        // 7. Weekly report availability
        if (prefs.isEnabled(ParentNotificationCategory.WEEKLY_REPORT_AVAILABLE)) {
            alerts += ParentAcademicNotification(
                id = "notif_weekly_report_${weeklyReport.endEpochDay}",
                title = "Weekly Academic Report Ready",
                message = "Report for ${weeklyReport.weekLabel} (${weeklyReport.completedTopicsCount}/${weeklyReport.assignedTopicsCount} topics) is ready to view or export as PDF.",
                category = ParentNotificationCategory.WEEKLY_REPORT_AVAILABLE.name,
                timestampEpochMs = weeklyReport.generatedAtEpochMs
            )
        }

        return alerts.sortedByDescending { it.timestampEpochMs }
    }

    // =========================================================================
    // STUDENT TRANSPARENCY DISCLOSURES
    // =========================================================================

    fun getStudentSharingDisclosures(): List<StudentSharedDataCategory> = listOf(
        StudentSharedDataCategory(
            title = "Daily Academic Schedule & Topic Completion",
            description = "Assigned daily subjects, completion status, and overdue topic counts.",
            isSharedWithGuardians = true
        ),
        StudentSharedDataCategory(
            title = "Daily Theory Tests & Formal Exam Participation",
            description = "Test submission timestamps, missed test alerts, and upcoming formal exam dates.",
            isSharedWithGuardians = true
        ),
        StudentSharedDataCategory(
            title = "Published Daily Test & Formal Examination Marks",
            description = "Only official Administrator-approved and published marks are shared with linked guardians.",
            isSharedWithGuardians = true
        ),
        StudentSharedDataCategory(
            title = "Weekly & Monthly Reports & Revision Analytics",
            description = "Subject-wise trends, weak topics, exam readiness indicator, and exportable weekly PDF.",
            isSharedWithGuardians = true
        ),
        StudentSharedDataCategory(
            title = "Unpublished AI Evaluations, Draft Marks & Private Notes",
            description = "Unpublished AI evaluation reports, draft marks, in-progress answers, personal study notes, and flashcards remain strictly private.",
            isSharedWithGuardians = false
        ),
        StudentSharedDataCategory(
            title = "Account Credentials & Other Students' Records",
            description = "Passwords, auth tokens, and peer student data are never accessible to guardians.",
            isSharedWithGuardians = false
        )
    )

    // =========================================================================
    // CLOUD FIRESTORE SYNC (REAL DATABASE)
    // =========================================================================

    /**
     * Live real-time Firestore listeners so:
     * - Admin phone immediately sees newly signed-in students, incoming parent link requests, active links & messages.
     * - Parent phone immediately sees Admin approvals, revocations & Admin replies.
     * - Student phone immediately sees linked guardians & profile updates.
     */
    fun observeCloudLinkingRealtime(
        actorUid: String,
        isAdmin: Boolean
    ): Flow<Unit> = callbackFlow {
        val db = firestoreOrNull()
        if (db == null || actorUid.isBlank()) {
            trySend(Unit)
            close()
            return@callbackFlow
        }

        val registrations = mutableListOf<ListenerRegistration>()

        fun handleSnapshotError(collection: String, error: Throwable?) {
            if (error != null) {
                Log.w(TAG, "Realtime listener on $collection paused: ${error.message}")
            }
        }

        if (isAdmin) {
            registrations += db.collection("student_profiles").addSnapshotListener { snap, err ->
                handleSnapshotError("student_profiles", err)
                val list = snap?.documents?.mapNotNull { parseStudentDoc(it) }.orEmpty()
                if (list.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        runCatching { parentDao.upsertStudentProfiles(list) }
                        trySend(Unit)
                    }
                }
            }
            registrations += db.collection("parent_invitations").addSnapshotListener { snap, err ->
                handleSnapshotError("parent_invitations", err)
                val list = snap?.documents?.mapNotNull { parseInvitationDoc(it) }.orEmpty()
                if (list.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        runCatching { parentDao.upsertInvitations(list) }
                        trySend(Unit)
                    }
                }
            }
            registrations += db.collection("parent_link_requests").addSnapshotListener { snap, err ->
                handleSnapshotError("parent_link_requests", err)
                val list = snap?.documents?.mapNotNull { parseLinkRequestDoc(it) }.orEmpty()
                if (list.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        runCatching { parentDao.upsertLinkRequests(list) }
                        trySend(Unit)
                    }
                }
            }
            registrations += db.collection("parent_student_links").addSnapshotListener { snap, err ->
                handleSnapshotError("parent_student_links", err)
                val list = snap?.documents?.mapNotNull { parseLinkDoc(it) }.orEmpty()
                if (list.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        runCatching { parentDao.upsertLinks(list) }
                        trySend(Unit)
                    }
                }
            }
            registrations += db.collection("parent_admin_messages").addSnapshotListener { snap, err ->
                handleSnapshotError("parent_admin_messages", err)
                val list = snap?.documents?.mapNotNull { parseMessageDoc(it) }.orEmpty()
                if (list.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        runCatching { parentDao.upsertMessages(list) }
                        trySend(Unit)
                    }
                }
            }
        } else {
            // Parent's own link requests
            registrations += db.collection("parent_link_requests")
                .whereEqualTo("parentUid", actorUid)
                .addSnapshotListener { snap, err ->
                    handleSnapshotError("parent_link_requests(parent)", err)
                    val list = snap?.documents?.mapNotNull { parseLinkRequestDoc(it) }.orEmpty()
                    if (list.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            runCatching { parentDao.upsertLinkRequests(list) }
                            trySend(Unit)
                        }
                    }
                }
            // Links where actor is Parent
            registrations += db.collection("parent_student_links")
                .whereEqualTo("parentUid", actorUid)
                .addSnapshotListener { snap, err ->
                    handleSnapshotError("parent_student_links(parent)", err)
                    val list = snap?.documents?.mapNotNull { parseLinkDoc(it) }.orEmpty()
                    if (list.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            runCatching { parentDao.upsertLinks(list) }
                            trySend(Unit)
                        }
                    }
                }
            // Links where actor is Student
            registrations += db.collection("parent_student_links")
                .whereEqualTo("studentUid", actorUid)
                .addSnapshotListener { snap, err ->
                    handleSnapshotError("parent_student_links(student)", err)
                    val list = snap?.documents?.mapNotNull { parseLinkDoc(it) }.orEmpty()
                    if (list.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            runCatching { parentDao.upsertLinks(list) }
                            trySend(Unit)
                        }
                    }
                }
            // Parent-Admin messages
            registrations += db.collection("parent_admin_messages")
                .whereEqualTo("parentUid", actorUid)
                .addSnapshotListener { snap, err ->
                    handleSnapshotError("parent_admin_messages(parent)", err)
                    val list = snap?.documents?.mapNotNull { parseMessageDoc(it) }.orEmpty()
                    if (list.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            runCatching { parentDao.upsertMessages(list) }
                            trySend(Unit)
                        }
                    }
                }
        }

        awaitClose {
            registrations.forEach { reg -> runCatching { reg.remove() } }
        }
    }

    suspend fun syncParentDataFromCloud(
        actorUid: String,
        isAdmin: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val db = firestoreOrNull() ?: return@runCatching
            try {
                if (isAdmin) {
                    syncCollectionStudents(db)
                    syncCollectionInvitations(db)
                    syncCollectionLinkRequests(db, filterParentUid = null)
                    syncCollectionLinks(db, filterParentUid = null, filterStudentUid = null)
                    syncCollectionMessages(db, filterParentUid = null)
                } else {
                    // Sync parent's own link requests, active links, notification prefs & messages
                    runCatching { syncCollectionLinkRequests(db, filterParentUid = actorUid) }
                    runCatching { syncCollectionLinks(db, filterParentUid = actorUid, filterStudentUid = null) }
                    runCatching { syncCollectionLinks(db, filterParentUid = null, filterStudentUid = actorUid) }
                    runCatching { syncCollectionMessages(db, filterParentUid = actorUid) }
                    runCatching { syncParentNotificationPrefsFromCloud(db, actorUid) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Partial parent cloud sync error (offline cache preserved): ${t.message}")
            }
        }
    }

    private fun parseStudentDoc(doc: DocumentSnapshot): StudentProfileEntity? {
        val uid = doc.getString("studentUid") ?: doc.id
        if (uid.isBlank()) return null
        return StudentProfileEntity(
            studentUid = uid,
            studentCode = doc.getString("studentCode") ?: generateStudentCode(uid),
            fullName = doc.getString("fullName") ?: "MBBS Student",
            email = doc.getString("email") ?: "",
            collegeName = doc.getString("collegeName") ?: "",
            academicYearLabel = doc.getString("academicYear") ?: "MBBS",
            batchLabel = "",
            isActive = doc.getBoolean("active") ?: true,
            createdAtEpochMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAtEpochMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
            synced = true
        )
    }

    private fun parseInvitationDoc(doc: DocumentSnapshot): ParentInvitationEntity? {
        val id = doc.getString("invitationId") ?: doc.id
        val studentUid = doc.getString("studentUid") ?: return null
        val codeHash = doc.getString("codeHash") ?: return null
        return ParentInvitationEntity(
            invitationId = id,
            studentUid = studentUid,
            studentCode = doc.getString("studentCode") ?: "",
            studentName = doc.getString("studentName") ?: "",
            codeHash = codeHash,
            codeHint = doc.getString("codeHint") ?: "MEDP-••••",
            status = doc.getString("status") ?: ParentInvitationStatus.ACTIVE.name,
            singleUse = true,
            createdByAdminUid = doc.getString("createdByAdminUid") ?: "",
            createdAtEpochMs = doc.getLong("createdAtEpochMs") ?: System.currentTimeMillis(),
            expiresAtEpochMs = doc.getLong("expiresAtEpochMs") ?: System.currentTimeMillis(),
            redeemedByParentUid = doc.getString("redeemedByParentUid"),
            redeemedAtEpochMs = doc.getLong("redeemedAtEpochMs"),
            revokedByAdminUid = doc.getString("revokedByAdminUid"),
            revokedAtEpochMs = doc.getLong("revokedAtEpochMs"),
            revokeReason = doc.getString("revokeReason") ?: "",
            synced = true
        )
    }

    private fun parseLinkRequestDoc(doc: DocumentSnapshot): ParentLinkRequestEntity? {
        val id = doc.getString("requestId") ?: doc.id
        val parentUid = doc.getString("parentUid") ?: return null
        val studentUid = doc.getString("studentUid") ?: return null
        return ParentLinkRequestEntity(
            requestId = id,
            invitationId = doc.getString("invitationId") ?: "",
            invitationCodeHint = doc.getString("invitationCodeHint") ?: "",
            parentUid = parentUid,
            parentName = doc.getString("parentName") ?: "Parent",
            parentVerifiedContact = doc.getString("verifiedContact") ?: "",
            parentAuthProvider = ParentAuthProvider.EMAIL.name,
            studentUid = studentUid,
            studentCode = doc.getString("studentCode") ?: "",
            studentName = doc.getString("studentName") ?: "",
            relationship = doc.getString("relationship") ?: ParentRelationship.GUARDIAN.name,
            status = doc.getString("status") ?: ParentLinkRequestStatus.PENDING.name,
            requestedAtEpochMs = doc.getLong("requestedAtEpochMs") ?: System.currentTimeMillis(),
            reviewedAtEpochMs = doc.getLong("reviewedAtEpochMs"),
            reviewedByAdminUid = doc.getString("reviewedByAdminUid"),
            reviewNotes = doc.getString("reviewNotes") ?: "",
            synced = true
        )
    }

    private fun parseLinkDoc(doc: DocumentSnapshot): ParentStudentLinkEntity? {
        val linkId = doc.getString("linkId") ?: doc.id
        val parentUid = doc.getString("parentUid") ?: return null
        val studentUid = doc.getString("studentUid") ?: return null
        return ParentStudentLinkEntity(
            linkId = linkId,
            parentUid = parentUid,
            parentName = doc.getString("parentName") ?: "Guardian",
            parentVerifiedContact = doc.getString("parentContact") ?: "",
            studentUid = studentUid,
            studentCode = doc.getString("studentCode") ?: "",
            studentName = doc.getString("studentName") ?: "Student",
            relationship = doc.getString("relationship") ?: ParentRelationship.GUARDIAN.name,
            status = doc.getString("status") ?: ParentStudentLinkStatus.ACTIVE.name,
            approvedByAdminUid = doc.getString("approvedByAdminUid") ?: "",
            approvedAtEpochMs = doc.getLong("approvedAtEpochMs") ?: System.currentTimeMillis(),
            sourceInvitationId = doc.getString("sourceInvitationId") ?: "",
            sourceRequestId = doc.getString("sourceRequestId") ?: "",
            revokedByAdminUid = doc.getString("revokedByAdminUid"),
            revokedAtEpochMs = doc.getLong("revokedAtEpochMs"),
            revokeReason = doc.getString("revokeReason") ?: "",
            synced = true
        )
    }

    private fun parseMessageDoc(doc: DocumentSnapshot): ParentAdminMessageEntity? {
        val msgId = doc.getString("messageId") ?: doc.id
        val parentUid = doc.getString("parentUid") ?: return null
        val studentUid = doc.getString("studentUid") ?: return null
        return ParentAdminMessageEntity(
            messageId = msgId,
            threadId = doc.getString("threadId") ?: "${parentUid}_${studentUid}",
            parentUid = parentUid,
            parentName = doc.getString("parentName") ?: "Guardian",
            studentUid = studentUid,
            studentName = doc.getString("studentName") ?: "Student",
            senderUid = doc.getString("senderUid") ?: "",
            senderRole = doc.getString("senderRole") ?: MedAsUserRole.PARENT.name,
            senderName = doc.getString("senderName") ?: "",
            subject = doc.getString("subject") ?: "",
            body = doc.getString("body") ?: "",
            createdAtEpochMs = doc.getLong("createdAtEpochMs") ?: System.currentTimeMillis(),
            isReadByAdmin = doc.getBoolean("isReadByAdmin") ?: false,
            isReadByParent = doc.getBoolean("isReadByParent") ?: false,
            synced = true
        )
    }

    private suspend fun syncCollectionStudents(db: FirebaseFirestore) {
        val snap = db.collection("student_profiles").get().await()
        val list = snap.documents.mapNotNull { parseStudentDoc(it) }
        if (list.isNotEmpty()) parentDao.upsertStudentProfiles(list)
    }

    private suspend fun syncCollectionInvitations(db: FirebaseFirestore) {
        val snap = db.collection("parent_invitations").get().await()
        val list = snap.documents.mapNotNull { parseInvitationDoc(it) }
        if (list.isNotEmpty()) parentDao.upsertInvitations(list)
    }

    private suspend fun syncCollectionLinkRequests(db: FirebaseFirestore, filterParentUid: String?) {
        val query = if (filterParentUid != null) {
            db.collection("parent_link_requests").whereEqualTo("parentUid", filterParentUid)
        } else {
            db.collection("parent_link_requests")
        }
        val snap = query.get().await()
        val list = snap.documents.mapNotNull { parseLinkRequestDoc(it) }
        if (list.isNotEmpty()) parentDao.upsertLinkRequests(list)
    }

    private suspend fun syncCollectionLinks(
        db: FirebaseFirestore,
        filterParentUid: String?,
        filterStudentUid: String?
    ) {
        val query = when {
            filterParentUid != null -> db.collection("parent_student_links").whereEqualTo("parentUid", filterParentUid)
            filterStudentUid != null -> db.collection("parent_student_links").whereEqualTo("studentUid", filterStudentUid)
            else -> db.collection("parent_student_links")
        }
        val snap = query.get().await()
        val list = snap.documents.mapNotNull { parseLinkDoc(it) }
        if (list.isNotEmpty()) parentDao.upsertLinks(list)
    }

    private suspend fun syncCollectionMessages(db: FirebaseFirestore, filterParentUid: String?) {
        val query = if (filterParentUid != null) {
            db.collection("parent_admin_messages").whereEqualTo("parentUid", filterParentUid)
        } else {
            db.collection("parent_admin_messages")
        }
        val snap = query.get().await()
        val list = snap.documents.mapNotNull { parseMessageDoc(it) }
        if (list.isNotEmpty()) parentDao.upsertMessages(list)
    }

    private suspend fun syncParentNotificationPrefsFromCloud(db: FirebaseFirestore, parentUid: String) {
        val doc = db.collection("parent_notification_prefs").document(parentUid).get().await()
        if (!doc.exists()) return
        parentDao.upsertNotificationPrefs(
            ParentNotificationPrefsEntity(
                parentUid = parentUid,
                dailyScheduleCompleted = doc.getBoolean("dailyScheduleCompleted") ?: true,
                dailyTestSubmitted = doc.getBoolean("dailyTestSubmitted") ?: true,
                formalExamCompleted = doc.getBoolean("formalExamCompleted") ?: true,
                resultsPublished = doc.getBoolean("resultsPublished") ?: true,
                missedTests = doc.getBoolean("missedTests") ?: true,
                overdueTopics = doc.getBoolean("overdueTopics") ?: true,
                weeklyReportAvailable = doc.getBoolean("weeklyReportAvailable") ?: true,
                updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: System.currentTimeMillis(),
                synced = true
            )
        )
    }

    private suspend fun pushParentProfileToCloud(entity: ParentProfileEntity) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("parent_profiles").document(entity.parentUid)
            val exists = docRef.get().await().exists()
            if (exists) {
                val updates = hashMapOf<String, Any?>(
                    "fullName" to entity.fullName.take(120),
                    "verifiedEmail" to entity.email.ifBlank { null },
                    "verifiedPhone" to entity.phoneNumber.ifBlank { null },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = hashMapOf<String, Any?>(
                    "parentUid" to entity.parentUid,
                    "fullName" to entity.fullName.take(120),
                    "verifiedEmail" to entity.email.ifBlank { null },
                    "verifiedPhone" to entity.phoneNumber.ifBlank { null },
                    "authProvider" to entity.authProvider,
                    "role" to MedAsUserRole.PARENT.name,
                    "activeLinkCount" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            parentDao.upsertParentProfile(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push parent_profile deferred: ${it.message}") }
    }

    private suspend fun syncParentActiveLinkCountToCloud(
        parentUid: String,
        parentName: String,
        parentContact: String,
        activeCount: Int
    ) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("parent_profiles").document(parentUid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "activeLinkCount" to activeCount.coerceIn(0, 50),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val isEmail = parentContact.contains("@")
                val payload = hashMapOf<String, Any?>(
                    "parentUid" to parentUid,
                    "fullName" to parentName.trim().ifBlank { "Parent / Guardian" }.take(120),
                    "verifiedEmail" to if (isEmail) parentContact.trim().take(180) else null,
                    "verifiedPhone" to if (!isEmail && parentContact.isNotBlank()) parentContact.trim().take(32) else null,
                    "authProvider" to if (isEmail) ParentAuthProvider.EMAIL.name else ParentAuthProvider.PHONE.name,
                    "role" to MedAsUserRole.PARENT.name,
                    "activeLinkCount" to activeCount.coerceIn(0, 50),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
        }.onFailure { Log.w(TAG, "Cloud sync parent activeLinkCount deferred: ${it.message}") }
    }

    private suspend fun pushStudentProfileToCloud(entity: StudentProfileEntity) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("student_profiles").document(entity.studentUid)
            val exists = docRef.get().await().exists()
            if (exists) {
                val updates = hashMapOf<String, Any?>(
                    "studentCode" to entity.studentCode.take(48),
                    "fullName" to entity.fullName.take(120),
                    "email" to entity.email.take(180),
                    "academicYear" to entity.academicYearLabel.ifBlank { "MBBS" }.take(64),
                    "collegeName" to entity.collegeName.ifBlank { null }?.take(160),
                    "active" to entity.isActive,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = hashMapOf<String, Any?>(
                    "studentUid" to entity.studentUid,
                    "studentCode" to entity.studentCode.take(48),
                    "fullName" to entity.fullName.take(120),
                    "email" to entity.email.take(180),
                    "academicYear" to entity.academicYearLabel.ifBlank { "MBBS" }.take(64),
                    "collegeName" to entity.collegeName.ifBlank { null }?.take(160),
                    "active" to entity.isActive,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            parentDao.upsertStudentProfile(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push student_profile deferred: ${it.message}") }
    }

    private suspend fun pushInvitationToCloud(entity: ParentInvitationEntity, isNew: Boolean) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val invRef = db.collection("parent_invitations").document(entity.invitationId)
            val codeRef = db.collection("parent_invitation_codes").document(entity.codeHash)
            val invExists = if (isNew) false else invRef.get().await().exists()
            val codeExists = if (isNew) false else codeRef.get().await().exists()

            val baseFields = hashMapOf<String, Any?>(
                "invitationId" to entity.invitationId,
                "studentUid" to entity.studentUid,
                "studentName" to entity.studentName.take(120),
                "studentCode" to entity.studentCode.take(48),
                "codeHash" to entity.codeHash,
                "codeHint" to entity.codeHint.take(32),
                "status" to entity.status,
                "expiresAtEpochMs" to entity.expiresAtEpochMs,
                "createdByAdminUid" to entity.createdByAdminUid,
                "createdAtEpochMs" to entity.createdAtEpochMs,
                "redeemedByParentUid" to entity.redeemedByParentUid,
                "redeemedAtEpochMs" to entity.redeemedAtEpochMs,
                "revokedByAdminUid" to entity.revokedByAdminUid,
                "revokedAtEpochMs" to entity.revokedAtEpochMs,
                "revokeReason" to entity.revokeReason.ifBlank { null },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createPayload = HashMap(baseFields).apply {
                this["createdAt"] = FieldValue.serverTimestamp()
            }

            if (invExists) {
                invRef.update(baseFields).await()
            } else {
                invRef.set(createPayload).await()
            }
            if (codeExists) {
                codeRef.update(baseFields).await()
            } else {
                codeRef.set(createPayload).await()
            }
            parentDao.upsertInvitation(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push parent_invitation deferred: ${it.message}") }
    }

    private suspend fun pushLinkRequestToCloud(
        entity: ParentLinkRequestEntity,
        isNew: Boolean,
        invitationCodeHash: String? = null
    ) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("parent_link_requests").document(entity.requestId)
            val exists = if (isNew) false else docRef.get().await().exists()
            if (exists) {
                val updates = hashMapOf<String, Any?>(
                    "status" to entity.status,
                    "reviewedByAdminUid" to entity.reviewedByAdminUid,
                    "reviewedAtEpochMs" to entity.reviewedAtEpochMs,
                    "reviewNotes" to entity.reviewNotes.ifBlank { null },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = hashMapOf<String, Any?>(
                    "requestId" to entity.requestId,
                    "invitationId" to entity.invitationId,
                    "invitationCodeHint" to entity.invitationCodeHint,
                    "parentUid" to entity.parentUid,
                    "parentName" to entity.parentName.take(120),
                    "verifiedContact" to entity.parentVerifiedContact.take(180),
                    "studentUid" to entity.studentUid,
                    "studentName" to entity.studentName.take(120),
                    "studentCode" to entity.studentCode.take(48),
                    "relationship" to entity.relationship,
                    "status" to entity.status,
                    "requestedAtEpochMs" to entity.requestedAtEpochMs,
                    "reviewedByAdminUid" to entity.reviewedByAdminUid,
                    "reviewedAtEpochMs" to entity.reviewedAtEpochMs,
                    "reviewNotes" to entity.reviewNotes.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!invitationCodeHash.isNullOrBlank()) {
                    payload["invitationCodeHash"] = invitationCodeHash
                }
                docRef.set(payload).await()
            }
            parentDao.upsertLinkRequest(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push parent_link_request deferred: ${it.message}") }
    }

    private suspend fun pushLinkToCloud(entity: ParentStudentLinkEntity, isNew: Boolean) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("parent_student_links").document(entity.linkId)
            val exists = if (isNew) false else docRef.get().await().exists()
            if (exists) {
                val updates = hashMapOf<String, Any?>(
                    "status" to entity.status,
                    "revokedByAdminUid" to entity.revokedByAdminUid,
                    "revokedAtEpochMs" to entity.revokedAtEpochMs,
                    "revokeReason" to entity.revokeReason.ifBlank { null },
                    "relationship" to entity.relationship,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = hashMapOf<String, Any?>(
                    "linkId" to entity.linkId,
                    "parentUid" to entity.parentUid,
                    "parentName" to entity.parentName.take(120),
                    "parentContact" to entity.parentVerifiedContact.take(180),
                    "studentUid" to entity.studentUid,
                    "studentName" to entity.studentName.take(120),
                    "studentCode" to entity.studentCode.take(48),
                    "relationship" to entity.relationship,
                    "status" to entity.status,
                    "sourceRequestId" to entity.sourceRequestId,
                    "approvedByAdminUid" to entity.approvedByAdminUid,
                    "approvedAtEpochMs" to entity.approvedAtEpochMs,
                    "revokedByAdminUid" to entity.revokedByAdminUid,
                    "revokedAtEpochMs" to entity.revokedAtEpochMs,
                    "revokeReason" to entity.revokeReason.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            parentDao.upsertLink(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push parent_student_link deferred: ${it.message}") }
    }

    private suspend fun pushMessageToCloud(entity: ParentAdminMessageEntity) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val payload = hashMapOf<String, Any>(
                "messageId" to entity.messageId,
                "threadId" to entity.threadId,
                "parentUid" to entity.parentUid,
                "parentName" to entity.parentName,
                "studentUid" to entity.studentUid,
                "studentName" to entity.studentName,
                "senderUid" to entity.senderUid,
                "senderRole" to entity.senderRole,
                "senderName" to entity.senderName,
                "subject" to entity.subject,
                "body" to entity.body,
                "createdAtEpochMs" to entity.createdAtEpochMs,
                "isReadByAdmin" to entity.isReadByAdmin,
                "isReadByParent" to entity.isReadByParent,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("parent_admin_messages").document(entity.messageId)
                .set(payload).await()
            parentDao.upsertMessage(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push parent_admin_message deferred: ${it.message}") }
    }

    private suspend fun pushNotificationPrefsToCloud(entity: ParentNotificationPrefsEntity) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("parent_notification_prefs").document(entity.parentUid)
            val exists = docRef.get().await().exists()
            val payload = hashMapOf<String, Any>(
                "parentUid" to entity.parentUid,
                "dailyScheduleCompleted" to entity.dailyScheduleCompleted,
                "dailyTestSubmitted" to entity.dailyTestSubmitted,
                "formalExamCompleted" to entity.formalExamCompleted,
                "resultsPublished" to entity.resultsPublished,
                "missedTests" to entity.missedTests,
                "overdueTopics" to entity.overdueTopics,
                "weeklyReportAvailable" to entity.weeklyReportAvailable,
                "updatedAtEpochMs" to entity.updatedAtEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            parentDao.upsertNotificationPrefs(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push parent_notification_prefs deferred: ${it.message}") }
    }

    private suspend fun logAudit(
        action: String,
        actorUid: String,
        actorRole: MedAsUserRole,
        targetStudentUid: String = "",
        targetParentUid: String = "",
        invitationId: String = "",
        requestId: String = "",
        linkId: String = "",
        details: String
    ) {
        val now = System.currentTimeMillis()
        val logId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = AccessAuditLogEntity(
            logId = logId,
            action = action,
            actorUid = actorUid,
            actorRole = actorRole.name,
            targetStudentUid = targetStudentUid,
            targetParentUid = targetParentUid,
            invitationId = invitationId,
            requestId = requestId,
            linkId = linkId,
            details = details.take(600),
            timestampEpochMs = now,
            synced = false
        )
        parentDao.insertAuditLog(entity)
        val db = firestoreOrNull() ?: return
        if (actorRole == MedAsUserRole.ADMIN) {
            runCatching {
                val payload = hashMapOf<String, Any?>(
                    "logId" to entity.logId,
                    "action" to entity.action,
                    "actorUid" to entity.actorUid,
                    "actorRole" to entity.actorRole,
                    "targetStudentUid" to entity.targetStudentUid.ifBlank { null },
                    "targetParentUid" to entity.targetParentUid.ifBlank { null },
                    "invitationId" to entity.invitationId.ifBlank { null },
                    "linkId" to entity.linkId.ifBlank { null },
                    "reason" to entity.details,
                    "timestampEpochMs" to entity.timestampEpochMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection("access_audit_logs").document(entity.logId).set(payload).await()
                parentDao.insertAuditLog(entity.copy(synced = true))
            }.onFailure { Log.w(TAG, "Cloud push audit log deferred: ${it.message}") }
        }
    }

    // =========================================================================
    // HELPERS & MAPPERS
    // =========================================================================

    private data class CoreMonitoringBundle(
        val link: ParentStudentLinkEntity?,
        val topics: List<DailyScheduleTopicEntity>,
        val dailyTests: List<com.example.data.local.DailyTheoryTestEntity>,
        val formalExams: List<FormalExaminationEntity>,
        val submissions: List<AssessmentSubmissionEntity>
    )

    private fun generateSecureInvitationCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun chunk(len: Int): String = buildString(len) {
            repeat(len) { append(alphabet[secureRandom.nextInt(alphabet.length)]) }
        }
        return "MEDP-${chunk(4)}-${chunk(4)}-${chunk(4)}"
    }

    private fun generateStudentCode(studentUid: String): String {
        val suffix = studentUid.filter { it.isLetterOrDigit() }.uppercase(Locale.US).take(6).ifBlank { "0001" }
        return "MED-$suffix"
    }

    fun normalizeCode(raw: String): String =
        raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun formatScore(value: Double?): String {
        if (value == null) return "—"
        return if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
    }

    private fun AssessmentSubmission.toParentAssessmentRecord(): ParentAssessmentRecord {
        val isApproved = isPublishedToStudent &&
            status == SubmissionWorkflowStatus.PUBLISHED &&
            finalApprovedMarks != null

        val markStatus = if (isApproved) {
            ParentMarkStatus.ADMIN_APPROVED_PUBLISHED
        } else {
            ParentMarkStatus.SUBMITTED_UNDER_EVALUATION
        }

        // Strict privacy & integrity rule: NEVER expose provisional AI marks or unpublished evaluations to parents.
        val effectiveMarks = if (isApproved) finalApprovedMarks else null

        val pct = if (effectiveMarks != null && maxMarks > 0) {
            ((effectiveMarks * 100.0) / maxMarks).roundToInt().coerceIn(0, 100)
        } else null

        val missingPoints = if (isApproved) {
            aiEvaluation?.questionEvaluations
                ?.flatMap { it.missingPoints + it.incorrectStatements + it.contradictions }
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                .orEmpty()
        } else {
            emptyList()
        }

        return ParentAssessmentRecord(
            submissionId = id,
            assessmentKind = assessmentKind,
            assessmentTitle = assessmentTitle,
            subjectName = subjectName,
            scheduledDateEpochDay = scheduledDateEpochDay,
            markStatus = markStatus,
            aiProvisionalMarks = null,
            finalApprovedMarks = if (isApproved) finalApprovedMarks else null,
            maxMarks = maxMarks,
            effectivePercentage = pct,
            passed = pct?.let { it >= 50 },
            submittedAtEpochMs = submittedAtEpochMs,
            adminRemarks = if (isApproved) adminReview?.overallAdminRemarks.orEmpty() else "",
            missingPoints = missingPoints
        )
    }

    private fun DailyScheduleTopicEntity.toDomain(): DailyScheduleTopic = DailyScheduleTopic(
        id = id,
        scheduledDateEpochDay = scheduledDateEpochDay,
        subjectId = subjectId,
        subjectName = subjectName,
        chapterTitle = chapterTitle,
        topicTitle = topicTitle,
        subtopics = runCatching {
            json.decodeFromString(ListSerializer(String.serializer()), subtopicsJson)
        }.getOrDefault(emptyList()),
        expectedMinutes = expectedMinutes,
        isMandatory = isMandatory,
        status = ScheduleTopicStatus.fromRaw(status),
        completedAtEpochMs = completedAtEpochMs,
        completedByUid = completedByUid,
        lastModifiedAtEpochMs = lastModifiedAtEpochMs,
        lastModifiedByUid = lastModifiedByUid,
        lastModificationReason = lastModificationReason,
        reminderEnabled = reminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        orderIndex = orderIndex,
        assignedStudentUid = assignedStudentUid,
        createdByAdminUid = createdByAdminUid,
        synced = synced
    )

    private fun AssessmentSubmissionEntity.toDomain(): AssessmentSubmission = AssessmentSubmission(
        id = id,
        assessmentKind = AssessmentKind.fromRaw(assessmentKind),
        assessmentId = assessmentId,
        assessmentTitle = assessmentTitle,
        subjectName = subjectName,
        scheduledDateEpochDay = scheduledDateEpochDay,
        studentUid = studentUid,
        studentName = studentName,
        attemptNumber = attemptNumber,
        status = SubmissionWorkflowStatus.fromRaw(status),
        startedAtEpochMs = startedAtEpochMs,
        submittedAtEpochMs = submittedAtEpochMs,
        receiptCode = receiptCode,
        aiEvaluation = aiEvaluationJson?.let { raw ->
            runCatching { json.decodeFromString(AssessmentAiEvaluationReport.serializer(), raw) }.getOrNull()
        },
        adminReview = adminReviewJson?.let { raw ->
            runCatching { json.decodeFromString(AdminEvaluationReview.serializer(), raw) }.getOrNull()
        },
        maxMarks = maxMarks,
        aiProvisionalMarks = aiProvisionalMarks,
        finalApprovedMarks = finalApprovedMarks,
        isPublishedToStudent = isPublishedToStudent,
        synced = synced
    )

    private fun ParentProfileEntity.toDomain() = ParentProfile(
        parentUid = parentUid,
        fullName = fullName,
        email = email,
        phoneNumber = phoneNumber,
        verifiedContact = verifiedContact,
        authProvider = ParentAuthProvider.fromCode(authProvider),
        isContactVerified = isContactVerified,
        activeLinkCount = activeLinkCount,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun StudentProfileEntity.toDomain() = StudentProfile(
        studentUid = studentUid,
        studentCode = studentCode,
        fullName = fullName,
        email = email,
        collegeName = collegeName,
        academicYearLabel = academicYearLabel,
        batchLabel = batchLabel,
        isActive = isActive,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun ParentInvitationEntity.toDomain() = ParentInvitation(
        invitationId = invitationId,
        studentUid = studentUid,
        studentCode = studentCode,
        studentName = studentName,
        codeHash = codeHash,
        codeHint = codeHint,
        status = ParentInvitationStatus.fromCode(status),
        singleUse = singleUse,
        createdByAdminUid = createdByAdminUid,
        createdByAdminEmail = createdByAdminEmail,
        createdAtEpochMs = createdAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        redeemedByParentUid = redeemedByParentUid,
        redeemedAtEpochMs = redeemedAtEpochMs,
        revokedByAdminUid = revokedByAdminUid,
        revokedAtEpochMs = revokedAtEpochMs,
        revokeReason = revokeReason
    )

    private fun ParentLinkRequestEntity.toDomain() = ParentLinkRequest(
        requestId = requestId,
        invitationId = invitationId,
        invitationCodeHint = invitationCodeHint,
        parentUid = parentUid,
        parentName = parentName,
        parentVerifiedContact = parentVerifiedContact,
        parentAuthProvider = ParentAuthProvider.fromCode(parentAuthProvider),
        studentUid = studentUid,
        studentCode = studentCode,
        studentName = studentName,
        relationship = ParentRelationship.fromCode(relationship),
        status = ParentLinkRequestStatus.fromCode(status),
        requestedAtEpochMs = requestedAtEpochMs,
        reviewedAtEpochMs = reviewedAtEpochMs,
        reviewedByAdminUid = reviewedByAdminUid,
        reviewedByAdminEmail = reviewedByAdminEmail,
        reviewNotes = reviewNotes
    )

    private fun ParentStudentLinkEntity.toDomain() = ParentStudentLink(
        linkId = linkId,
        parentUid = parentUid,
        parentName = parentName,
        parentVerifiedContact = parentVerifiedContact,
        studentUid = studentUid,
        studentCode = studentCode,
        studentName = studentName,
        relationship = ParentRelationship.fromCode(relationship),
        status = ParentStudentLinkStatus.fromCode(status),
        approvedByAdminUid = approvedByAdminUid,
        approvedAtEpochMs = approvedAtEpochMs,
        sourceInvitationId = sourceInvitationId,
        sourceRequestId = sourceRequestId,
        revokedByAdminUid = revokedByAdminUid,
        revokedAtEpochMs = revokedAtEpochMs,
        revokeReason = revokeReason
    )

    private fun AccessAuditLogEntity.toDomain() = AccessAuditLogEntry(
        logId = logId,
        action = action,
        actorUid = actorUid,
        actorRole = runCatching { MedAsUserRole.valueOf(actorRole) }.getOrDefault(MedAsUserRole.ADMIN),
        targetStudentUid = targetStudentUid,
        targetParentUid = targetParentUid,
        invitationId = invitationId,
        requestId = requestId,
        linkId = linkId,
        details = details,
        timestampEpochMs = timestampEpochMs
    )

    private fun ParentAdminMessageEntity.toDomain() = ParentAdminMessage(
        messageId = messageId,
        threadId = threadId,
        parentUid = parentUid,
        parentName = parentName,
        studentUid = studentUid,
        studentName = studentName,
        senderUid = senderUid,
        senderRole = runCatching { MedAsUserRole.valueOf(senderRole) }.getOrDefault(MedAsUserRole.PARENT),
        senderName = senderName,
        subject = subject,
        body = body,
        createdAtEpochMs = createdAtEpochMs,
        isReadByAdmin = isReadByAdmin,
        isReadByParent = isReadByParent
    )

    private fun ParentNotificationPrefsEntity.toDomain() = ParentNotificationPreferences(
        parentUid = parentUid,
        dailyScheduleCompleted = dailyScheduleCompleted,
        dailyTestSubmitted = dailyTestSubmitted,
        formalExamCompleted = formalExamCompleted,
        resultsPublished = resultsPublished,
        missedTests = missedTests,
        overdueTopics = overdueTopics,
        weeklyReportAvailable = weeklyReportAvailable,
        updatedAtEpochMs = updatedAtEpochMs
    )

    companion object {
        private const val TAG = "ParentMonitoringRepo"
    }
}
