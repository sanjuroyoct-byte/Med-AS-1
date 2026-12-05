package com.example.ui.parent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.college.CollegeExamRepository
import com.example.data.parent.ParentDailyReviewRepository
import com.example.data.parent.ParentMonitoringRepository
import com.example.domain.model.AccessAuditLogEntry
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminSatisfactionAnalytics
import com.example.domain.model.GeneratedParentInvitation
import com.example.domain.model.ParentAdminMessage
import com.example.domain.model.ParentInvitation
import com.example.domain.model.ParentLinkRequest
import com.example.domain.model.ParentStudentLink
import com.example.domain.model.StudentProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminParentManagementUiState(
    val adminAccess: AdminAccessState = AdminAccessState(),
    val students: List<StudentProfile> = emptyList(),
    val invitations: List<ParentInvitation> = emptyList(),
    val linkRequests: List<ParentLinkRequest> = emptyList(),
    val links: List<ParentStudentLink> = emptyList(),
    val messages: List<ParentAdminMessage> = emptyList(),
    val auditLogs: List<AccessAuditLogEntry> = emptyList(),
    val satisfactionAnalytics: AdminSatisfactionAnalytics = AdminSatisfactionAnalytics(),
    val latestGeneratedInvitation: GeneratedParentInvitation? = null,
    val isSyncing: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class AdminParentManagementViewModel(
    private val adminUid: String,
    private val adminName: String,
    private val adminEmail: String,
    private val repository: ParentMonitoringRepository,
    private val reviewRepository: ParentDailyReviewRepository,
    private val collegeRepo: CollegeExamRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminParentManagementUiState())
    val uiState: StateFlow<AdminParentManagementUiState> = _uiState.asStateFlow()

    init {
        observeAdminAccess()
        observeData()
        observeAdminCloudRealtime()
    }

    private fun observeAdminAccess() {
        viewModelScope.launch {
            collegeRepo.observeAdminAccess(adminUid).collect { access ->
                _uiState.update { it.copy(adminAccess = access) }
                if (access.isAdmin) {
                    syncNow()
                }
            }
        }
    }

    private fun observeAdminCloudRealtime() {
        viewModelScope.launch {
            collegeRepo.observeAdminAccess(adminUid)
                .map { it.isAdmin }
                .distinctUntilChanged()
                .flatMapLatest { isAdmin ->
                    if (!isAdmin) {
                        flowOf(Unit)
                    } else {
                        merge(
                            repository.observeCloudLinkingRealtime(actorUid = adminUid, isAdmin = true),
                            reviewRepository.observeCloudReviewsRealtime(actorUid = adminUid, isAdmin = true)
                        )
                    }
                }
                .collect {}
        }
    }

    private fun observeData() {
        viewModelScope.launch {
            combine(
                repository.observeActiveStudents(),
                repository.observeAllInvitations(),
                repository.observeAllLinkRequests(),
                repository.observeAllLinks()
            ) { students, invitations, requests, links ->
                QuadData(students, invitations, requests, links)
            }.combine(
                combine(
                    repository.observeAllParentAdminMessages(),
                    repository.observeRecentAuditLogs(),
                    reviewRepository.observeAdminSatisfactionAnalytics()
                ) { msgs, logs, sat -> Triple(msgs, logs, sat) }
            ) { quad, triple ->
                quad to triple
            }.collect { (quad, triple) ->
                val (msgs, logs, sat) = triple
                _uiState.update { state ->
                    state.copy(
                        students = quad.students,
                        invitations = quad.invitations,
                        linkRequests = quad.requests,
                        links = quad.links,
                        messages = msgs,
                        auditLogs = logs,
                        satisfactionAnalytics = sat
                    )
                }
            }
        }
    }

    fun syncNow() {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        if (!isAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            repository.syncParentDataFromCloud(actorUid = adminUid, isAdmin = true)
            reviewRepository.syncReviewsFromCloud(actorUid = adminUid, isAdmin = true)
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun registerStudent(
        studentUid: String,
        studentCode: String,
        fullName: String,
        email: String,
        academicYear: String,
        collegeName: String
    ) {
        if (!_uiState.value.adminAccess.isAdmin) {
            _uiState.update { it.copy(errorMessage = "Administrator access required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = repository.registerOrSyncStudentProfile(
                studentUid = studentUid.trim(),
                studentCode = studentCode.trim(),
                fullName = fullName.trim(),
                email = email.trim(),
                collegeName = collegeName.trim(),
                academicYearLabel = academicYear.trim().ifBlank { "MBBS" }
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { profile ->
                        state.copy(
                            isBusy = false,
                            statusMessage = "Student ${profile.fullName} (${profile.studentCode}) registered for parent linking."
                        )
                    },
                    onFailure = { err ->
                        state.copy(isBusy = false, errorMessage = err.message ?: "Failed to register student.")
                    }
                )
            }
        }
    }

    fun generateInvitation(studentUid: String, ttlHours: Int = 24) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = repository.createParentInvitation(
                isAdmin = isAdmin,
                adminUid = adminUid,
                adminEmail = adminEmail,
                studentUid = studentUid,
                ttlHours = ttlHours
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { generated ->
                        state.copy(
                            isBusy = false,
                            latestGeneratedInvitation = generated,
                            statusMessage = "Single-use invitation generated for ${generated.invitation.studentName}. Copy and share securely."
                        )
                    },
                    onFailure = { err ->
                        state.copy(isBusy = false, errorMessage = err.message ?: "Unable to generate invitation.")
                    }
                )
            }
        }
    }

    fun dismissGeneratedInvitation() {
        _uiState.update { it.copy(latestGeneratedInvitation = null) }
    }

    fun revokeInvitation(invitationId: String, reason: String) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            val result = repository.revokeParentInvitation(
                isAdmin = isAdmin,
                adminUid = adminUid,
                invitationId = invitationId,
                reason = reason
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { state.copy(statusMessage = "Invitation revoked.") },
                    onFailure = { err -> state.copy(errorMessage = err.message ?: "Revocation failed.") }
                )
            }
        }
    }

    fun reviewLinkRequest(requestId: String, approve: Boolean, notes: String) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = repository.reviewLinkRequest(
                isAdmin = isAdmin,
                adminUid = adminUid,
                adminEmail = adminEmail,
                requestId = requestId,
                approve = approve,
                reviewNotes = notes
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isBusy = false,
                            statusMessage = if (approve) {
                                "Guardian link approved and activated."
                            } else {
                                "Guardian link request rejected."
                            }
                        )
                    },
                    onFailure = { err ->
                        state.copy(isBusy = false, errorMessage = err.message ?: "Review failed.")
                    }
                )
            }
        }
    }

    fun revokeParentLink(linkId: String, reason: String) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            val result = repository.revokeParentLink(
                isAdmin = isAdmin,
                adminUid = adminUid,
                linkId = linkId,
                reason = reason
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { state.copy(statusMessage = "Guardian access revoked immediately.") },
                    onFailure = { err -> state.copy(errorMessage = err.message ?: "Revocation failed.") }
                )
            }
        }
    }

    fun replyToParent(parentUid: String, studentUid: String, subject: String, body: String) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            val result = repository.sendAdminReplyToParent(
                isAdmin = isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { adminEmail.ifBlank { "Academic Administrator" } },
                parentUid = parentUid,
                studentUid = studentUid,
                subject = subject,
                body = body
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { state.copy(statusMessage = "Reply delivered to guardian.") },
                    onFailure = { err -> state.copy(errorMessage = err.message ?: "Failed to send reply.") }
                )
            }
        }
    }

    fun updateReviewPolicy(gracePeriodHours: Int, lowRatingThreshold: Int) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = reviewRepository.updateReviewPolicy(
                isAdmin = isAdmin,
                adminUid = adminUid,
                gracePeriodHours = gracePeriodHours,
                lowRatingThreshold = lowRatingThreshold
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { policy ->
                        state.copy(
                            isBusy = false,
                            statusMessage = "Review policy updated: ${policy.gracePeriodHours}h grace period, alert at <=${policy.lowRatingThreshold}★."
                        )
                    },
                    onFailure = { err ->
                        state.copy(isBusy = false, errorMessage = err.message ?: "Failed to update policy.")
                    }
                )
            }
        }
    }

    fun grantScheduleOverride(studentUid: String, targetEpochDay: Long, reason: String) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = reviewRepository.grantAdminScheduleOverride(
                isAdmin = isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { adminEmail.ifBlank { "Administrator" } },
                studentUid = studentUid,
                targetEpochDay = targetEpochDay,
                reason = reason
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isBusy = false,
                            statusMessage = "Authorized Admin override recorded. Student's next-day schedule is now unlocked."
                        )
                    },
                    onFailure = { err ->
                        state.copy(isBusy = false, errorMessage = err.message ?: "Failed to apply schedule override.")
                    }
                )
            }
        }
    }

    fun acknowledgeLowRating(reviewId: String, reviewNote: String) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = reviewRepository.acknowledgeLowRatingReview(
                isAdmin = isAdmin,
                adminUid = adminUid,
                reviewId = reviewId,
                reviewNote = reviewNote
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isBusy = false,
                            statusMessage = "Low satisfaction rating marked as reviewed with audit note."
                        )
                    },
                    onFailure = { err ->
                        state.copy(isBusy = false, errorMessage = err.message ?: "Failed to acknowledge low rating.")
                    }
                )
            }
        }
    }

    fun correctParentReview(reviewId: String, newStarRating: Int, newFeedback: String, reason: String) {
        val isAdmin = _uiState.value.adminAccess.isAdmin
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = reviewRepository.correctParentDailyReviewAsAdmin(
                isAdmin = isAdmin,
                adminUid = adminUid,
                reviewId = reviewId,
                newStarRating = newStarRating,
                newFeedback = newFeedback,
                correctionReason = reason
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isBusy = false,
                            statusMessage = "Audited review correction recorded ($newStarRating/5 stars)."
                        )
                    },
                    onFailure = { err ->
                        state.copy(isBusy = false, errorMessage = err.message ?: "Failed to correct review.")
                    }
                )
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private data class QuadData(
        val students: List<StudentProfile>,
        val invitations: List<ParentInvitation>,
        val requests: List<ParentLinkRequest>,
        val links: List<ParentStudentLink>
    )

    class Factory(
        private val adminUid: String,
        private val adminName: String,
        private val adminEmail: String,
        private val repository: ParentMonitoringRepository,
        private val reviewRepository: ParentDailyReviewRepository,
        private val collegeRepo: CollegeExamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdminParentManagementViewModel(
                adminUid = adminUid,
                adminName = adminName,
                adminEmail = adminEmail,
                repository = repository,
                reviewRepository = reviewRepository,
                collegeRepo = collegeRepo
            ) as T
        }
    }
}
