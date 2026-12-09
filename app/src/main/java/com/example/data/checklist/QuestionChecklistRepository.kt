package com.example.data.checklist

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class ChecklistSyncStatus {
    IDLE,
    SYNCING,
    SYNCED,
    OFFLINE_SAVED
}

/**
 * Offline-first + permanent account-linked Firebase Firestore persistence for the
 * TIMES MEDICO Question Preparation Checklist.
 *
 * Every student's completed checkboxes are stored at:
 *   Firestore collection `question_checklist_progress`, document `{studentUid}`
 * with a `completedMap` (questionId -> Boolean) and `timestamps` (questionId -> Long epochMs).
 *
 * When a student signs out, switches devices, or reinstalls, signing back in with the same
 * Firebase account immediately restores all completed checkboxes via real-time snapshot sync.
 */
class QuestionChecklistRepository(
    private val context: Context,
    private val dao: QuestionChecklistDao
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseFirestore.getInstance() else null
        }.getOrNull()
    }

    fun observeCompletedQuestionIds(studentUid: String): Flow<Set<String>> {
        val uid = studentUid.ifBlank { "local_student" }
        return dao.observeProgressForStudent(uid).map { rows ->
            rows.asSequence()
                .filter { it.isCompleted }
                .map { it.questionId }
                .toSet()
        }
    }

    /**
     * Subscribes to real-time cloud updates for this student's checklist document so any
     * checkboxes saved on another device or previous login are restored immediately.
     */
    fun observeCloudRealtime(studentUid: String): Flow<ChecklistSyncStatus> = callbackFlow {
        val uid = studentUid.trim()
        val db = firestore
        if (uid.isBlank() || uid == "local_student" || db == null) {
            trySend(ChecklistSyncStatus.OFFLINE_SAVED)
            awaitClose { }
            return@callbackFlow
        }

        trySend(ChecklistSyncStatus.SYNCING)
        var registration: ListenerRegistration? = null
        try {
            registration = db.collection(COLLECTION_NAME)
                .document(uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Checklist realtime listener error: ${error.localizedMessage}")
                        trySend(ChecklistSyncStatus.OFFLINE_SAVED)
                        return@addSnapshotListener
                    }
                    repoScope.launch {
                        try {
                            if (snapshot != null && snapshot.exists()) {
                                mergeRemoteDocumentIntoLocal(
                                    studentUid = uid,
                                    completedMapRaw = snapshot.get("completedMap") as? Map<*, *>,
                                    timestampsRaw = snapshot.get("timestamps") as? Map<*, *>
                                )
                            }
                            pushUnsyncedLocalToCloud(uid)
                            trySend(ChecklistSyncStatus.SYNCED)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            Log.w(TAG, "Failed merging checklist snapshot: ${t.localizedMessage}")
                            trySend(ChecklistSyncStatus.OFFLINE_SAVED)
                        }
                    }
                }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to attach checklist listener: ${t.localizedMessage}")
            trySend(ChecklistSyncStatus.OFFLINE_SAVED)
        }

        awaitClose {
            registration?.remove()
        }
    }

    /**
     * Toggles a single question checkbox immediately in Room and persists permanently in Firebase.
     */
    suspend fun setQuestionCompleted(
        studentUid: String,
        questionId: String,
        completed: Boolean
    ): ChecklistSyncStatus = withContext(Dispatchers.IO) {
        val uid = studentUid.ifBlank { "local_student" }
        val now = System.currentTimeMillis()
        dao.upsertItem(
            QuestionChecklistProgressEntity(
                studentUid = uid,
                questionId = questionId,
                isCompleted = completed,
                updatedAtEpochMs = now,
                synced = false
            )
        )
        pushAllLocalToCloud(uid)
    }

    suspend fun syncNow(studentUid: String): ChecklistSyncStatus = withContext(Dispatchers.IO) {
        val uid = studentUid.trim()
        val db = firestore ?: return@withContext ChecklistSyncStatus.OFFLINE_SAVED
        if (uid.isBlank() || uid == "local_student") return@withContext ChecklistSyncStatus.OFFLINE_SAVED

        return@withContext try {
            val snap = db.collection(COLLECTION_NAME).document(uid).get().await()
            if (snap.exists()) {
                mergeRemoteDocumentIntoLocal(
                    studentUid = uid,
                    completedMapRaw = snap.get("completedMap") as? Map<*, *>,
                    timestampsRaw = snap.get("timestamps") as? Map<*, *>
                )
            }
            pushAllLocalToCloud(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Manual checklist sync failed (local progress preserved): ${t.localizedMessage}")
            ChecklistSyncStatus.OFFLINE_SAVED
        }
    }

    private suspend fun mergeRemoteDocumentIntoLocal(
        studentUid: String,
        completedMapRaw: Map<*, *>?,
        timestampsRaw: Map<*, *>?
    ) {
        if (completedMapRaw == null) return
        val localByQid = dao.getProgressForStudentSync(studentUid).associateBy { it.questionId }
        val toUpsert = mutableListOf<QuestionChecklistProgressEntity>()

        for ((rawKey, rawVal) in completedMapRaw) {
            val qid = rawKey as? String ?: continue
            val remoteDone = rawVal as? Boolean ?: continue
            val remoteTs = (timestampsRaw?.get(qid) as? Number)?.toLong() ?: 1L
            val local = localByQid[qid]
            if (local == null || remoteTs >= local.updatedAtEpochMs) {
                if (local == null || local.isCompleted != remoteDone || !local.synced) {
                    toUpsert.add(
                        QuestionChecklistProgressEntity(
                            studentUid = studentUid,
                            questionId = qid,
                            isCompleted = remoteDone,
                            updatedAtEpochMs = maxOf(remoteTs, local?.updatedAtEpochMs ?: 0L),
                            synced = true
                        )
                    )
                }
            }
        }
        if (toUpsert.isNotEmpty()) {
            dao.upsertItems(toUpsert)
        }
    }

    private suspend fun pushUnsyncedLocalToCloud(studentUid: String): ChecklistSyncStatus {
        val localRows = dao.getProgressForStudentSync(studentUid)
        if (localRows.none { !it.synced }) {
            return ChecklistSyncStatus.SYNCED
        }
        return pushAllLocalToCloud(studentUid)
    }

    private suspend fun pushAllLocalToCloud(studentUid: String): ChecklistSyncStatus {
        val db = firestore ?: return ChecklistSyncStatus.OFFLINE_SAVED
        if (studentUid.isBlank() || studentUid == "local_student") {
            return ChecklistSyncStatus.OFFLINE_SAVED
        }
        val localRows = dao.getProgressForStudentSync(studentUid)
        val completedMap = mutableMapOf<String, Boolean>()
        val timestamps = mutableMapOf<String, Long>()
        var latestTs = System.currentTimeMillis()

        localRows.forEach { row ->
            completedMap[row.questionId] = row.isCompleted
            timestamps[row.questionId] = row.updatedAtEpochMs
            if (row.updatedAtEpochMs > latestTs) latestTs = row.updatedAtEpochMs
        }

        val payload = hashMapOf<String, Any>(
            "studentUid" to studentUid,
            "completedMap" to completedMap,
            "timestamps" to timestamps,
            "completedCount" to localRows.count { it.isCompleted },
            "updatedAtEpochMs" to latestTs
        )

        return try {
            db.collection(COLLECTION_NAME)
                .document(studentUid)
                .set(payload, SetOptions.merge())
                .await()
            dao.markAllSynced(studentUid)
            ChecklistSyncStatus.SYNCED
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Checklist cloud save deferred (kept locally in Room): ${t.localizedMessage}")
            ChecklistSyncStatus.OFFLINE_SAVED
        }
    }

    companion object {
        private const val TAG = "QuestionChecklistRepo"
        const val COLLECTION_NAME = "question_checklist_progress"
    }
}
