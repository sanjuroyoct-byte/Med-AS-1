package com.example.ui.auth

import android.util.Log
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.CloudSyncSummary
import com.example.data.firebase.CloudUserProfile
import com.example.data.firebase.signOutGoogleAccount
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsLearningDao
import com.example.data.offline.NetworkConnectivityMonitor
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CloudSyncViewModel(
    private val cloudRepository: CloudSyncRepository,
    private val syllabusRepository: SyllabusRepository,
    private val dao: MedAsDao,
    private val learningDao: MedAsLearningDao? = null,
    private val prefsStore: StudentPreferencesDataStore,
    private val currentUserId: String,
    private val networkMonitor: NetworkConnectivityMonitor? = null
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = networkMonitor?.isOnline ?: MutableStateFlow(true)

    val cloudProfileState: StateFlow<UiState<CloudUserProfile?>> =
        cloudRepository.observeUserProfile(currentUserId)
            .map<CloudUserProfile?, UiState<CloudUserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing user cloud profile", rootError)
                emit(UiState.Error(rootError.message ?: "Unable to observe cloud profile."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _syncSummary = MutableStateFlow(CloudSyncSummary())
    val syncSummary: StateFlow<CloudSyncSummary> = _syncSummary.asStateFlow()

    private var activeSyncJob: Job? = null

    init {
        if (isOnline.value) {
            syncNow(preferCloudProfileIfPresent = false)
        }
        networkMonitor?.let { monitor ->
            viewModelScope.launch {
                monitor.isOnline
                    .drop(1)
                    .collect { connected ->
                        if (connected) {
                            Log.d(TAG, "Connectivity restored; auto-syncing offline study progress.")
                            syncNow(preferCloudProfileIfPresent = false)
                        }
                    }
            }
        }
    }

    fun syncNow(preferCloudProfileIfPresent: Boolean = false) {
        if (activeSyncJob?.isActive == true) return
        if (networkMonitor != null && !networkMonitor.refreshNow()) {
            _syncSummary.value = _syncSummary.value.copy(
                isSyncing = false,
                statusMessage = "Offline mode active. Study progress will sync automatically when online."
            )
            return
        }
        val handler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
            Log.e(TAG, "Uncaught exception during cloud sync", throwable)
            _syncSummary.value = _syncSummary.value.copy(
                isSyncing = false,
                errorMessage = throwable.localizedMessage ?: "Cloud sync failed."
            )
        }
        activeSyncJob = viewModelScope.launch(handler) {
            _syncSummary.value = _syncSummary.value.copy(
                isSyncing = true,
                errorMessage = null,
                statusMessage = null
            )
            val result = cloudRepository.syncBidirectional(
                userId = currentUserId,
                syllabusRepository = syllabusRepository,
                dao = dao,
                learningDao = learningDao,
                prefsStore = prefsStore,
                preferCloudProfileIfPresent = preferCloudProfileIfPresent
            )
            result.onSuccess { summary ->
                _syncSummary.value = summary
            }.onFailure { err ->
                _syncSummary.value = _syncSummary.value.copy(
                    isSyncing = false,
                    errorMessage = err.localizedMessage ?: "Cloud sync failed."
                )
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager?,
        onSignOutComplete: () -> Unit = {}
    ) {
        signOutGoogleAccount(
            credentialManager = credentialManager,
            scope = viewModelScope,
            beforeSignOutCleanup = {
                activeSyncJob?.cancel()
                activeSyncJob = null
            },
            onSignOutComplete = onSignOutComplete
        )
    }

    fun clearSyncStatus() {
        _syncSummary.value = _syncSummary.value.copy(statusMessage = null, errorMessage = null)
    }

    private companion object {
        const val TAG = "CloudSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
