package com.example.ui.parent

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.AcademicManagementRepository
import com.example.data.parent.ParentDailyReviewRepository
import com.example.data.parent.ParentMonitoringRepository
import com.example.data.pdf.ParentWeeklyReportPdfExporter
import com.example.domain.model.DailyAcademicReviewSummary
import com.example.domain.model.ParentAdminMessage
import com.example.domain.model.ParentAuthProvider
import com.example.domain.model.ParentLinkRequest
import com.example.domain.model.ParentMonitoringSnapshot
import com.example.domain.model.ParentNotificationPreferences
import com.example.domain.model.ParentProfile
import com.example.domain.model.ParentRelationship
import com.example.domain.model.ParentStudentLink
import com.google.firebase.Firebase
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class ParentPortalUiState(
    val parentUid: String = "",
    val parentName: String = "",
    val parentContact: String = "",
    val isContactVerified: Boolean = false,
    val profile: ParentProfile? = null,
    val activeLinks: List<ParentStudentLink> = emptyList(),
    val linkRequests: List<ParentLinkRequest> = emptyList(),
    val selectedStudentUid: String? = null,
    val snapshot: ParentMonitoringSnapshot? = null,
    val dailyReviewSummaries: List<DailyAcademicReviewSummary> = emptyList(),
    val notificationPrefs: ParentNotificationPreferences = ParentNotificationPreferences(parentUid = ""),
    val messages: List<ParentAdminMessage> = emptyList(),
    val isSyncing: Boolean = false,
    val isSubmitting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ParentPortalViewModel(
    private val parentUid: String,
    private val parentDisplayName: String,
    private val parentEmail: String,
    private val parentPhone: String,
    private val isContactVerified: Boolean,
    private val authProvider: ParentAuthProvider,
    private val repository: ParentMonitoringRepository,
    private val reviewRepository: ParentDailyReviewRepository,
    private val academicRepository: AcademicManagementRepository? = null
) : ViewModel() {

    private val _selectedStudentUid = MutableStateFlow<String?>(null)
    private val _uiState = MutableStateFlow(
        ParentPortalUiState(
            parentUid = parentUid,
            parentName = parentDisplayName.ifBlank { "Parent / Guardian" },
            parentContact = parentEmail.ifBlank { parentPhone },
            isContactVerified = isContactVerified,
            notificationPrefs = ParentNotificationPreferences(parentUid = parentUid)
        )
    )
    val uiState: StateFlow<ParentPortalUiState> = _uiState.asStateFlow()

    init {
        initializeParentAccount()
        observePortalStreams()
        observeCloudRealtime()
    }

    private fun initializeParentAccount() {
        viewModelScope.launch {
            repository.ensureParentProfile(
                parentUid = parentUid,
                fullName = parentDisplayName,
                email = parentEmail,
                phoneNumber = parentPhone,
                authProvider = authProvider,
                isContactVerified = isContactVerified
            )
            syncNow()
        }
    }

    private fun observeCloudRealtime() {
        // Real-time listener for parent link requests, approved/revoked links, and admin replies
        viewModelScope.launch {
            repository.observeCloudLinkingRealtime(actorUid = parentUid, isAdmin = false).collect {}
        }
        // Whenever the parent's active linked students change (e.g., Admin approves a link),
        // immediately pull & subscribe to those students' schedules, daily tests, formal exams,
        // published results (never unpublished!), and daily review controls.
        viewModelScope.launch {
            repository.observeActiveLinksForParent(parentUid)
                .map { links -> links.map { it.studentUid }.distinct().sorted() }
                .distinctUntilChanged()
                .flatMapLatest { linkedUids ->
                    if (linkedUids.isEmpty()) {
                        flowOf(Unit)
                    } else {
                        academicRepository?.syncLinkedStudentAcademicDataForParent(linkedUids)
                        reviewRepository.syncReviewsFromCloud(actorUid = parentUid, isAdmin = false)
                        val streams = buildList {
                            academicRepository?.let {
                                add(it.observeCloudAcademicRealtime(isAdmin = false, linkedStudentUidsForParent = linkedUids))
                            }
                            add(
                                reviewRepository.observeCloudReviewsRealtime(
                                    actorUid = parentUid,
                                    isAdmin = false,
                                    linkedStudentUids = linkedUids
                                )
                            )
                        }
                        if (streams.isEmpty()) flowOf(Unit) else merge(*streams.toTypedArray())
                    }
                }
                .collect {}
        }
    }

    private fun observePortalStreams() {
        viewModelScope.launch {
            combine(
                repository.observeParentProfile(parentUid),
                repository.observeActiveLinksForParent(parentUid),
                repository.observeLinkRequestsForParent(parentUid),
                repository.observeNotificationPreferences(parentUid),
                _selectedStudentUid
            ) { profile, activeLinks, requests, prefs, chosenStudent ->
                val resolvedStudentUid = when {
                    chosenStudent != null && activeLinks.any { it.studentUid == chosenStudent } -> chosenStudent
                    else -> activeLinks.firstOrNull()?.studentUid
                }
                if (resolvedStudentUid != _selectedStudentUid.value) {
                    _selectedStudentUid.value = resolvedStudentUid
                }
                Triple(profile, activeLinks, requests) to (prefs to resolvedStudentUid)
            }.collect { (core, tail) ->
                val (profile, activeLinks, requests) = core
                val (prefs, studentUid) = tail
                _uiState.update { state ->
                    state.copy(
                        profile = profile,
                        parentName = profile?.fullName?.takeIf { it.isNotBlank() } ?: state.parentName,
                        isContactVerified = state.isContactVerified || (profile?.isContactVerified == true),
                        activeLinks = activeLinks,
                        linkRequests = requests,
                        notificationPrefs = prefs,
                        selectedStudentUid = studentUid
                    )
                }
            }
        }

        viewModelScope.launch {
            _selectedStudentUid.flatMapLatest { studentUid ->
                if (studentUid.isNullOrBlank()) {
                    flowOf(Triple<ParentMonitoringSnapshot?, List<ParentAdminMessage>, List<DailyAcademicReviewSummary>>(null, emptyList(), emptyList()))
                } else {
                    combine(
                        repository.observeAuthorizedMonitoringSnapshot(parentUid, studentUid),
                        repository.observeMessagesForParentAndStudent(parentUid, studentUid),
                        reviewRepository.observeParentDailyReviewSummaries(parentUid, studentUid)
                    ) { snapshot, msgs, reviews -> Triple(snapshot, msgs, reviews) }
                }
            }.collect { (snapshot, msgs, reviews) ->
                _uiState.update { state ->
                    state.copy(
                        snapshot = snapshot,
                        messages = msgs,
                        dailyReviewSummaries = reviews
                    )
                }
            }
        }
    }

    fun selectStudent(studentUid: String) {
        _selectedStudentUid.value = studentUid
    }

    fun syncNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            repository.syncParentDataFromCloud(actorUid = parentUid, isAdmin = false)
            val linkedStudentUids = runCatching {
                repository.observeActiveLinksForParent(parentUid).first().map { it.studentUid }.distinct()
            }.getOrDefault(_uiState.value.activeLinks.map { it.studentUid }.distinct())
            if (linkedStudentUids.isNotEmpty()) {
                academicRepository?.syncLinkedStudentAcademicDataForParent(linkedStudentUids)
            }
            reviewRepository.syncReviewsFromCloud(actorUid = parentUid, isAdmin = false)
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun submitDailySatisfactionReview(
        academicEpochDay: Long,
        starRating: Int,
        feedback: String
    ) {
        val studentUid = _uiState.value.selectedStudentUid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            val result = reviewRepository.submitParentDailyReview(
                parentUid = parentUid,
                studentUid = studentUid,
                academicEpochDay = academicEpochDay,
                starRating = starRating,
                feedback = feedback
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { review ->
                        val extra = if (review.isLowRating) {
                            " Administrator has been notified for academic follow-up."
                        } else {
                            ""
                        }
                        state.copy(
                            isSubmitting = false,
                            statusMessage = "Submitted ${review.starRating}/5 daily satisfaction review. Next day's schedule is now unlocked.$extra"
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isSubmitting = false,
                            errorMessage = err.message ?: "Unable to submit daily satisfaction review."
                        )
                    }
                )
            }
        }
    }

    fun updateParentProfileName(fullName: String) {
        val cleanName = fullName.trim()
        if (cleanName.length < 2) {
            _uiState.update { it.copy(errorMessage = "Please enter your full name (at least 2 characters).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            runCatching {
                Firebase.auth.currentUser?.let { user ->
                    val req = UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
                    user.updateProfile(req).await()
                }
            }
            val verifiedNow = _uiState.value.isContactVerified
            repository.ensureParentProfile(
                parentUid = parentUid,
                fullName = cleanName,
                email = parentEmail,
                phoneNumber = parentPhone,
                authProvider = authProvider,
                isContactVerified = verifiedNow
            )
            _uiState.update {
                it.copy(
                    parentName = cleanName,
                    isSubmitting = false,
                    statusMessage = "Parent profile saved."
                )
            }
        }
    }

    fun resendVerificationEmail() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            val result = runCatching {
                val user = Firebase.auth.currentUser
                    ?: throw IllegalStateException("No active Firebase session.")
                user.sendEmailVerification().await()
            }
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isSubmitting = false,
                            statusMessage = "Verification email sent to ${parentEmail.ifBlank { "your email" }}. Open the link then tap Refresh."
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isSubmitting = false,
                            errorMessage = err.localizedMessage ?: "Unable to resend verification email."
                        )
                    }
                )
            }
        }
    }

    fun refreshEmailVerificationStatus() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            val result = runCatching {
                val user = Firebase.auth.currentUser
                    ?: throw IllegalStateException("No active Firebase session.")
                user.reload().await()
                user.isEmailVerified || !user.phoneNumber.isNullOrBlank()
            }
            result.fold(
                onSuccess = { verified ->
                    if (verified) {
                        repository.ensureParentProfile(
                            parentUid = parentUid,
                            fullName = _uiState.value.parentName,
                            email = parentEmail,
                            phoneNumber = parentPhone,
                            authProvider = authProvider,
                            isContactVerified = true
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isContactVerified = verified,
                            isSubmitting = false,
                            statusMessage = if (verified) {
                                "Contact verified! You can now submit your Administrator invitation code."
                            } else {
                                "Email is still unverified. Please click the verification link in your inbox first."
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = err.localizedMessage ?: "Failed to refresh verification status."
                        )
                    }
                }
            )
        }
    }

    fun redeemInvitationCode(
        rawCode: String,
        relationship: ParentRelationship,
        profileNameOverride: String? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            val resolvedName = profileNameOverride?.trim()?.takeIf { it.length >= 2 } ?: _uiState.value.parentName
            val verifiedNow = _uiState.value.isContactVerified
            if (resolvedName != _uiState.value.parentName) {
                repository.ensureParentProfile(
                    parentUid = parentUid,
                    fullName = resolvedName,
                    email = parentEmail,
                    phoneNumber = parentPhone,
                    authProvider = authProvider,
                    isContactVerified = verifiedNow
                )
            }
            val result = repository.redeemInvitationCode(
                parentUid = parentUid,
                parentName = resolvedName,
                parentVerifiedContact = _uiState.value.parentContact,
                parentAuthProvider = authProvider,
                isContactVerified = verifiedNow,
                rawCode = rawCode,
                relationship = relationship
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = { req ->
                        state.copy(
                            parentName = resolvedName,
                            isSubmitting = false,
                            statusMessage = "Link request submitted for ${req.studentName}. Awaiting administrator verification."
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isSubmitting = false,
                            errorMessage = err.message ?: "Unable to redeem invitation code."
                        )
                    }
                )
            }
        }
    }

    fun updateNotificationPrefs(updated: ParentNotificationPreferences) {
        viewModelScope.launch {
            val result = repository.saveNotificationPreferences(updated.copy(parentUid = parentUid))
            result.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Failed to save preferences.") }
            }
        }
    }

    fun sendMessageToAdmin(subject: String, body: String) {
        val studentUid = _uiState.value.selectedStudentUid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
            val result = repository.sendParentMessageToAdmin(
                parentUid = parentUid,
                studentUid = studentUid,
                subject = subject,
                body = body
            )
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isSubmitting = false,
                            statusMessage = "Message sent securely to the Academic Administrator."
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isSubmitting = false,
                            errorMessage = err.message ?: "Unable to send message."
                        )
                    }
                )
            }
        }
    }

    fun markAdminRepliesRead() {
        val studentUid = _uiState.value.selectedStudentUid ?: return
        viewModelScope.launch {
            repository.markAdminRepliesRead(parentUid, studentUid)
        }
    }

    fun exportWeeklyReportPdfToUri(context: Context, uri: Uri) {
        val report = _uiState.value.snapshot?.weeklyReport ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        ParentWeeklyReportPdfExporter.exportToStream(report, stream).getOrThrow()
                    } ?: error("Could not open selected file destination.")
                }
            }
            _uiState.update { state ->
                result.fold(
                    onSuccess = { pages ->
                        state.copy(statusMessage = "Weekly Academic Report exported ($pages page PDF).")
                    },
                    onFailure = { err ->
                        state.copy(errorMessage = err.message ?: "PDF export failed.")
                    }
                )
            }
        }
    }

    fun exportWeeklyReportPdfToCache(context: Context, onReady: (File) -> Unit) {
        val report = _uiState.value.snapshot?.weeklyReport ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ParentWeeklyReportPdfExporter.exportToCacheFile(context, report)
            }
            result.fold(
                onSuccess = { file ->
                    _uiState.update { it.copy(statusMessage = "PDF prepared: ${file.name}") }
                    onReady(file)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "PDF generation failed.") }
                }
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    class Factory(
        private val parentUid: String,
        private val parentDisplayName: String,
        private val parentEmail: String,
        private val parentPhone: String,
        private val isContactVerified: Boolean,
        private val authProvider: ParentAuthProvider,
        private val repository: ParentMonitoringRepository,
        private val reviewRepository: ParentDailyReviewRepository,
        private val academicRepository: AcademicManagementRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ParentPortalViewModel(
                parentUid = parentUid,
                parentDisplayName = parentDisplayName,
                parentEmail = parentEmail,
                parentPhone = parentPhone,
                isContactVerified = isContactVerified,
                authProvider = authProvider,
                repository = repository,
                reviewRepository = reviewRepository,
                academicRepository = academicRepository
            ) as T
        }
    }
}
