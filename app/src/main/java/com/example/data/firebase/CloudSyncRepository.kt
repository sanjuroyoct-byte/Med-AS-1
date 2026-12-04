package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.local.FlashcardEntity
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsLearningDao
import com.example.data.local.NeetPgMockAttemptEntity
import com.example.data.local.RevisionBookEntryEntity
import com.example.data.local.StudyPlanTaskEntity
import com.example.data.local.StudySessionLogEntity
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.TimedExamQuestionProgress
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun assertMatchingUser(userId: String) {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user Firestore operation." }
    }

    fun observeUserProfile(userId: String): Flow<CloudUserProfile?> = flow {
        assertMatchingUser(userId)
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CloudUserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncBidirectional(
        userId: String,
        syllabusRepository: SyllabusRepository,
        dao: MedAsDao,
        learningDao: MedAsLearningDao? = null,
        prefsStore: StudentPreferencesDataStore,
        preferCloudProfileIfPresent: Boolean = false
    ): Result<CloudSyncSummary> {
        var currentPath = "users/$userId"
        var currentOp = OperationType.WRITE
        return try {
            assertMatchingUser(userId)
            syllabusRepository.ensureOfficialTmBanksImported()

            val userDocRef = db.collection("users").document(userId)
            val tasksCol = userDocRef.collection("studyTasks")
            val flashcardsCol = userDocRef.collection("flashcards")
            val revisionCol = userDocRef.collection("revisionEntries")
            val questionStatesCol = userDocRef.collection("questionStates")
            val examAttemptsCol = userDocRef.collection("examAttempts")
            val neetPgMocksCol = userDocRef.collection("neetPgMocks")
            val studyLogsCol = userDocRef.collection("studyLogs")

            // --- PHASE 1: READ CLOUD SNAPSHOTS ---
            currentOp = OperationType.GET
            currentPath = userDocRef.path
            val remoteProfileSnap = userDocRef.get().await()
            val remoteProfile = if (remoteProfileSnap.exists()) {
                remoteProfileSnap.toObject(
                    CloudUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }

            currentOp = OperationType.LIST
            currentPath = tasksCol.path
            val remoteTasks = tasksCol.get().await().toObjects(
                CloudStudyTask::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            currentPath = flashcardsCol.path
            val remoteFlashcards = flashcardsCol.get().await().toObjects(
                CloudFlashcard::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            currentPath = revisionCol.path
            val remoteRevisions = revisionCol.get().await().toObjects(
                CloudRevisionEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            currentPath = questionStatesCol.path
            val remoteQuestionStates = questionStatesCol.get().await().toObjects(
                CloudQuestionState::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            currentPath = examAttemptsCol.path
            val remoteExamAttempts = examAttemptsCol.get().await().toObjects(
                CloudExamAttempt::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            currentPath = neetPgMocksCol.path
            val remoteNeetMocks = if (learningDao != null) {
                neetPgMocksCol.get().await().toObjects(
                    CloudNeetPgMockAttempt::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else emptyList()

            currentPath = studyLogsCol.path
            val remoteStudyLogs = if (learningDao != null) {
                studyLogsCol.get().await().toObjects(
                    CloudStudySessionLog::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else emptyList()

            // --- PHASE 2: NON-DESTRUCTIVE MERGE INTO LOCAL ROOM & DATASTORE ---
            var pulledCount = 0
            val localPrefs = prefsStore.preferencesFlow.first()
            if (remoteProfile != null &&
                ((!localPrefs.onboardingCompleted && remoteProfile.onboardingCompleted) || preferCloudProfileIfPresent)
            ) {
                prefsStore.restoreFromCloud(
                    studentName = remoteProfile.studentName,
                    universityName = remoteProfile.universityName.orEmpty(),
                    activeYearId = remoteProfile.activeYearId,
                    dailyTargetHours = remoteProfile.dailyTargetHours.toInt(),
                    defaultMarks = remoteProfile.defaultMarks.toInt(),
                    preferredLevel = remoteProfile.preferredLevel.toInt(),
                    themeMode = remoteProfile.themeMode,
                    examCountdownLabel = remoteProfile.examCountdownLabel.orEmpty(),
                    onboardingCompleted = remoteProfile.onboardingCompleted
                )
                pulledCount += 1
            }

            withContext(Dispatchers.IO) {
                val localTaskIds = dao.getAllStudyPlanTasksSync().map { safeFirestoreDocId(it.id) }.toSet()
                val missingTasks = remoteTasks.filter { it.id !in localTaskIds }.map { remote ->
                    StudyPlanTaskEntity(
                        id = remote.id,
                        title = remote.title,
                        subjectId = remote.subjectId,
                        subjectName = remote.subjectName,
                        questionId = remote.questionId,
                        planPeriod = remote.planPeriod,
                        scheduledDateEpochDay = remote.scheduledDateEpochDay,
                        targetMinutes = remote.targetMinutes.toInt(),
                        isCompleted = remote.completed,
                        reminderEnabled = remote.reminderEnabled,
                        reminderHour = remote.reminderHour.toInt(),
                        reminderMinute = remote.reminderMinute.toInt(),
                        notes = remote.notes,
                        createdAtEpochMs = remote.clientCreatedAtMs,
                        completedAtEpochMs = null
                    )
                }
                if (missingTasks.isNotEmpty()) {
                    dao.insertStudyPlanTasksIgnore(missingTasks)
                    pulledCount += missingTasks.size
                }

                val localCardIds = dao.getAllFlashcardsSync().map { safeFirestoreDocId(it.id) }.toSet()
                val missingCards = remoteFlashcards.filter { it.id !in localCardIds }.map { remote ->
                    FlashcardEntity(
                        id = remote.id,
                        questionId = remote.questionId,
                        subjectId = remote.subjectId,
                        subjectName = remote.subjectName,
                        chapterTitle = remote.chapterTitle,
                        frontPrompt = remote.frontPrompt,
                        backAnswer = remote.backAnswer,
                        diagramJson = null,
                        isDifficult = remote.difficult,
                        repetitions = remote.repetitions.toInt(),
                        intervalDays = remote.intervalDays.toInt(),
                        easeFactor = remote.easeFactor.toFloat(),
                        nextReviewAtEpochMs = remote.nextReviewAtEpochMs,
                        lastReviewedAtEpochMs = remote.lastReviewedAtEpochMs,
                        createdAtEpochMs = remote.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
                if (missingCards.isNotEmpty()) {
                    dao.insertFlashcardsIgnore(missingCards)
                    pulledCount += missingCards.size
                }

                val existingQuestions = dao.getAllQuestionsSync().associateBy { it.id }
                val localRevisionsByQuestion = dao.getAllRevisionBookEntriesSync().associateBy { it.questionId }
                val missingRevisions = remoteRevisions.filter {
                    it.questionId in existingQuestions && it.questionId !in localRevisionsByQuestion
                }.map { remote ->
                    val ts = remote.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                    RevisionBookEntryEntity(
                        id = remote.id,
                        questionId = remote.questionId,
                        subjectId = remote.subjectId,
                        subjectName = remote.subjectName,
                        chapterTitle = remote.chapterTitle,
                        originalQuestion = remote.originalQuestion,
                        marks = remote.marks.toInt(),
                        personalNotes = remote.personalNotes,
                        savedAtEpochMs = remote.createdAt?.toDate()?.time ?: ts,
                        updatedAtEpochMs = ts
                    )
                }
                if (missingRevisions.isNotEmpty()) {
                    dao.insertRevisionBookEntriesIgnore(missingRevisions)
                    pulledCount += missingRevisions.size
                }

                remoteQuestionStates.forEach { remoteState ->
                    val localQ = existingQuestions[remoteState.questionId] ?: return@forEach
                    if (remoteState.bookmarked && !localQ.isBookmarked) {
                        dao.updateQuestionBookmark(remoteState.questionId, true)
                        pulledCount += 1
                    }
                    if (remoteState.asramFirstInternal && !localQ.isAsramFirstInternal) {
                        dao.updateQuestionAsramTag(remoteState.questionId, true)
                        pulledCount += 1
                    }
                    if (localQ.answerStatus == "PENDING" && remoteState.answerStatus != "PENDING") {
                        dao.updateQuestionAnswerStatus(remoteState.questionId, remoteState.answerStatus)
                        pulledCount += 1
                    }
                }

                if (learningDao != null) {
                    val localMockIds = learningDao.getAllNeetPgMockAttemptsSync()
                        .map { safeFirestoreDocId(it.id) }.toSet()
                    val missingMocks = remoteNeetMocks.filter { it.id !in localMockIds }.map { r ->
                        NeetPgMockAttemptEntity(
                            id = r.id,
                            modeTitle = r.modeTitle,
                            subjectFilter = r.subjectFilter,
                            totalQuestions = r.totalQuestions.toInt(),
                            correctCount = r.correctCount.toInt(),
                            wrongCount = r.wrongCount.toInt(),
                            skippedCount = r.skippedCount.toInt(),
                            scoreMarks = r.scoreMarks.toInt(),
                            maxMarks = r.maxMarks.toInt(),
                            durationMinutes = r.durationMinutes.toInt(),
                            completedAtEpochMs = r.completedAtEpochMs,
                            synced = true
                        )
                    }
                    if (missingMocks.isNotEmpty()) {
                        learningDao.insertNeetPgMockAttemptsIgnore(missingMocks)
                        pulledCount += missingMocks.size
                    }

                    val localLogIds = learningDao.getAllStudySessionLogsSync()
                        .map { safeFirestoreDocId(it.id) }.toSet()
                    val missingLogs = remoteStudyLogs.filter { it.id !in localLogIds }.map { r ->
                        StudySessionLogEntity(
                            id = r.id,
                            moduleType = r.moduleType,
                            subjectName = r.subjectName,
                            durationMinutes = r.durationMinutes.toInt(),
                            loggedDateEpochDay = r.loggedDateEpochDay,
                            createdAtEpochMs = r.clientCreatedAtMs,
                            synced = true
                        )
                    }
                    if (missingLogs.isNotEmpty()) {
                        learningDao.insertStudySessionLogsIgnore(missingLogs)
                        pulledCount += missingLogs.size
                    }
                }
            }

            // --- PHASE 3: PUSH LOCAL DATA TO CLOUD FIRESTORE ---
            var uploadedCount = 0
            val existingTaskIds = remoteTasks.map { it.id }.toSet()
            val existingCardIds = remoteFlashcards.map { it.id }.toSet()
            val existingRevisionIds = remoteRevisions.map { it.id }.toSet()
            val existingStateIds = remoteQuestionStates.map { it.id }.toSet()
            val existingAttemptIds = remoteExamAttempts.map { it.id }.toSet()

            val localTasks = withContext(Dispatchers.IO) { dao.getAllStudyPlanTasksSync() }
            for (task in localTasks) {
                val docId = safeFirestoreDocId(task.id)
                val docRef = tasksCol.document(docId)
                currentPath = docRef.path
                val safePeriod = if (task.planPeriod == "WEEKLY") "WEEKLY" else "DAILY"
                if (docId in existingTaskIds) {
                    currentOp = OperationType.UPDATE
                    val updateMap = mutableMapOf<String, Any>(
                        "title" to task.title.trim().ifBlank { "Study Task" }.take(200),
                        "subjectName" to task.subjectName.trim().take(80),
                        "planPeriod" to safePeriod,
                        "scheduledDateEpochDay" to task.scheduledDateEpochDay.coerceAtLeast(0L),
                        "targetMinutes" to task.targetMinutes.coerceIn(1, 600).toLong(),
                        "completed" to task.isCompleted,
                        "reminderEnabled" to task.reminderEnabled,
                        "reminderHour" to task.reminderHour.coerceIn(0, 23).toLong(),
                        "reminderMinute" to task.reminderMinute.coerceIn(0, 59).toLong(),
                        "notes" to task.notes.take(2000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    task.subjectId?.takeIf { it.isNotBlank() }?.let { updateMap["subjectId"] = it.take(64) }
                    task.questionId?.takeIf { it.isNotBlank() }?.let { updateMap["questionId"] = it.take(80) }
                    docRef.update(updateMap).await()
                } else {
                    currentOp = OperationType.CREATE
                    val createMap = mapOf(
                        "title" to task.title.trim().ifBlank { "Study Task" }.take(200),
                        "subjectId" to task.subjectId?.takeIf { it.isNotBlank() }?.take(64),
                        "subjectName" to task.subjectName.trim().take(80),
                        "questionId" to task.questionId?.takeIf { it.isNotBlank() }?.take(80),
                        "planPeriod" to safePeriod,
                        "scheduledDateEpochDay" to task.scheduledDateEpochDay.coerceAtLeast(0L),
                        "targetMinutes" to task.targetMinutes.coerceIn(1, 600).toLong(),
                        "completed" to task.isCompleted,
                        "reminderEnabled" to task.reminderEnabled,
                        "reminderHour" to task.reminderHour.coerceIn(0, 23).toLong(),
                        "reminderMinute" to task.reminderMinute.coerceIn(0, 59).toLong(),
                        "notes" to task.notes.take(2000),
                        "clientCreatedAtMs" to task.createdAtEpochMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    docRef.set(createMap).await()
                }
                uploadedCount += 1
            }

            val localCards = withContext(Dispatchers.IO) { dao.getAllFlashcardsSync() }
            for (card in localCards) {
                val docId = safeFirestoreDocId(card.id)
                val docRef = flashcardsCol.document(docId)
                currentPath = docRef.path
                if (docId in existingCardIds) {
                    currentOp = OperationType.UPDATE
                    val updateMap = mutableMapOf<String, Any>(
                        "subjectName" to card.subjectName.take(80),
                        "chapterTitle" to card.chapterTitle.take(160),
                        "frontPrompt" to card.frontPrompt.trim().ifBlank { "Flashcard" }.take(1000),
                        "backAnswer" to card.backAnswer.trim().ifBlank { "Review answer" }.take(8000),
                        "difficult" to card.isDifficult,
                        "repetitions" to card.repetitions.coerceIn(0, 1000).toLong(),
                        "intervalDays" to card.intervalDays.coerceIn(0, 36500).toLong(),
                        "easeFactor" to card.easeFactor.toDouble().coerceIn(1.0, 5.0),
                        "nextReviewAtEpochMs" to card.nextReviewAtEpochMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    card.questionId?.takeIf { it.isNotBlank() }?.let { updateMap["questionId"] = it.take(80) }
                    card.subjectId?.takeIf { it.isNotBlank() }?.let { updateMap["subjectId"] = it.take(64) }
                    card.lastReviewedAtEpochMs?.let { updateMap["lastReviewedAtEpochMs"] = it.coerceAtLeast(0L) }
                    docRef.update(updateMap).await()
                } else {
                    currentOp = OperationType.CREATE
                    val createMap = mapOf(
                        "questionId" to card.questionId?.takeIf { it.isNotBlank() }?.take(80),
                        "subjectId" to card.subjectId?.takeIf { it.isNotBlank() }?.take(64),
                        "subjectName" to card.subjectName.take(80),
                        "chapterTitle" to card.chapterTitle.take(160),
                        "frontPrompt" to card.frontPrompt.trim().ifBlank { "Flashcard" }.take(1000),
                        "backAnswer" to card.backAnswer.trim().ifBlank { "Review answer" }.take(8000),
                        "difficult" to card.isDifficult,
                        "repetitions" to card.repetitions.coerceIn(0, 1000).toLong(),
                        "intervalDays" to card.intervalDays.coerceIn(0, 36500).toLong(),
                        "easeFactor" to card.easeFactor.toDouble().coerceIn(1.0, 5.0),
                        "nextReviewAtEpochMs" to card.nextReviewAtEpochMs.coerceAtLeast(0L),
                        "lastReviewedAtEpochMs" to card.lastReviewedAtEpochMs?.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    docRef.set(createMap).await()
                }
                uploadedCount += 1
            }

            val localRevisions = withContext(Dispatchers.IO) { dao.getAllRevisionBookEntriesSync() }
            for (rev in localRevisions) {
                val docId = safeFirestoreDocId(rev.id)
                val docRef = revisionCol.document(docId)
                currentPath = docRef.path
                val validMarks = if (rev.marks in listOf(2, 3, 5, 10, 15)) rev.marks.toLong() else 5L
                if (docId in existingRevisionIds) {
                    currentOp = OperationType.UPDATE
                    docRef.update(
                        mapOf(
                            "subjectName" to rev.subjectName.take(80),
                            "chapterTitle" to rev.chapterTitle.take(160),
                            "originalQuestion" to rev.originalQuestion.trim().ifBlank { "Question" }.take(2000),
                            "marks" to validMarks,
                            "personalNotes" to rev.personalNotes.take(20000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    currentOp = OperationType.CREATE
                    docRef.set(
                        mapOf(
                            "questionId" to rev.questionId.take(80),
                            "subjectId" to rev.subjectId.take(64),
                            "subjectName" to rev.subjectName.take(80),
                            "chapterTitle" to rev.chapterTitle.take(160),
                            "originalQuestion" to rev.originalQuestion.trim().ifBlank { "Question" }.take(2000),
                            "marks" to validMarks,
                            "personalNotes" to rev.personalNotes.take(20000),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                uploadedCount += 1
            }

            val activeQuestionStates = withContext(Dispatchers.IO) {
                dao.getAllQuestionsSync().filter {
                    it.isBookmarked || it.isAsramFirstInternal || it.answerStatus != "PENDING"
                }
            }
            for (q in activeQuestionStates) {
                val docId = safeFirestoreDocId(q.id).take(80)
                val docRef = questionStatesCol.document(docId)
                currentPath = docRef.path
                val safeStatus = if (q.answerStatus in listOf("PENDING", "AWAITING_VERIFICATION", "COMPLETED")) {
                    q.answerStatus
                } else {
                    "PENDING"
                }
                if (docId in existingStateIds) {
                    currentOp = OperationType.UPDATE
                    docRef.update(
                        mapOf(
                            "answerStatus" to safeStatus,
                            "bookmarked" to q.isBookmarked,
                            "asramFirstInternal" to q.isAsramFirstInternal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    currentOp = OperationType.CREATE
                    docRef.set(
                        mapOf(
                            "questionId" to docId.take(80),
                            "answerStatus" to safeStatus,
                            "bookmarked" to q.isBookmarked,
                            "asramFirstInternal" to q.isAsramFirstInternal,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                uploadedCount += 1
            }

            val localAttempts = withContext(Dispatchers.IO) { dao.getAllTimedExamAttemptsSync() }
            for (attempt in localAttempts) {
                val docId = safeFirestoreDocId(attempt.id)
                val docRef = examAttemptsCol.document(docId)
                currentPath = docRef.path
                val totalMarks = attempt.totalMarks.coerceIn(1, 500).toLong()
                val scoredMarks = attempt.scoredMarks.coerceIn(0, totalMarks.toInt()).toLong()
                val qCount = runCatching {
                    json.decodeFromString(
                        ListSerializer(TimedExamQuestionProgress.serializer()),
                        attempt.itemsJson
                    ).size
                }.getOrDefault(1).coerceIn(1, 100).toLong()

                if (docId in existingAttemptIds) {
                    currentOp = OperationType.UPDATE
                    val updateMap = mutableMapOf<String, Any>(
                        "title" to attempt.title.trim().ifBlank { "Mock Theory Exam" }.take(200),
                        "subjectName" to attempt.subjectName.ifBlank { "MBBS" }.take(80),
                        "totalMarks" to totalMarks,
                        "durationMinutes" to attempt.durationMinutes.coerceIn(1, 600).toLong(),
                        "scoredMarks" to scoredMarks,
                        "questionCount" to qCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    attempt.subjectId?.takeIf { it.isNotBlank() }?.let { updateMap["subjectId"] = it.take(64) }
                    docRef.update(updateMap).await()
                } else {
                    currentOp = OperationType.CREATE
                    val createMap = mapOf(
                        "title" to attempt.title.trim().ifBlank { "Mock Theory Exam" }.take(200),
                        "subjectId" to attempt.subjectId?.takeIf { it.isNotBlank() }?.take(64),
                        "subjectName" to attempt.subjectName.ifBlank { "MBBS" }.take(80),
                        "totalMarks" to totalMarks,
                        "durationMinutes" to attempt.durationMinutes.coerceIn(1, 600).toLong(),
                        "scoredMarks" to scoredMarks,
                        "questionCount" to qCount,
                        "completedAtEpochMs" to attempt.completedAtEpochMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    docRef.set(createMap).await()
                }
                uploadedCount += 1
            }

            if (learningDao != null) {
                val existingNeetMockIds = remoteNeetMocks.map { it.id }.toSet()
                val unsyncedMocks = withContext(Dispatchers.IO) {
                    learningDao.getAllNeetPgMockAttemptsSync().filter { !it.synced }
                }
                val newlySyncedMockIds = mutableListOf<String>()
                for (mock in unsyncedMocks) {
                    val docId = safeFirestoreDocId(mock.id)
                    if (docId !in existingNeetMockIds) {
                        val docRef = neetPgMocksCol.document(docId)
                        currentPath = docRef.path
                        currentOp = OperationType.CREATE
                        docRef.set(
                            mapOf(
                                "modeTitle" to mock.modeTitle.ifBlank { "NEET-PG Mock" }.take(160),
                                "subjectFilter" to mock.subjectFilter.ifBlank { "All" }.take(80),
                                "totalQuestions" to mock.totalQuestions.coerceIn(1, 250).toLong(),
                                "correctCount" to mock.correctCount.coerceIn(0, mock.totalQuestions).toLong(),
                                "wrongCount" to mock.wrongCount.coerceIn(0, mock.totalQuestions).toLong(),
                                "skippedCount" to mock.skippedCount.coerceIn(0, mock.totalQuestions).toLong(),
                                "scoreMarks" to mock.scoreMarks.coerceIn(-250, mock.maxMarks.coerceAtLeast(1)).toLong(),
                                "maxMarks" to mock.maxMarks.coerceIn(1, 1000).toLong(),
                                "durationMinutes" to mock.durationMinutes.coerceIn(1, 300).toLong(),
                                "completedAtEpochMs" to mock.completedAtEpochMs.coerceAtLeast(0L),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        uploadedCount += 1
                    }
                    newlySyncedMockIds.add(mock.id)
                }
                if (newlySyncedMockIds.isNotEmpty()) {
                    withContext(Dispatchers.IO) { learningDao.markNeetPgMocksSynced(newlySyncedMockIds) }
                }

                val existingLogIds = remoteStudyLogs.map { it.id }.toSet()
                val unsyncedLogs = withContext(Dispatchers.IO) {
                    learningDao.getAllStudySessionLogsSync().filter { !it.synced }
                }
                val newlySyncedLogIds = mutableListOf<String>()
                for (log in unsyncedLogs) {
                    val docId = safeFirestoreDocId(log.id)
                    if (docId !in existingLogIds) {
                        val docRef = studyLogsCol.document(docId)
                        currentPath = docRef.path
                        currentOp = OperationType.CREATE
                        docRef.set(
                            mapOf(
                                "moduleType" to log.moduleType.ifBlank { "STUDY" }.take(64),
                                "subjectName" to log.subjectName.ifBlank { "MBBS" }.take(80),
                                "durationMinutes" to log.durationMinutes.coerceIn(1, 600).toLong(),
                                "loggedDateEpochDay" to log.loggedDateEpochDay.coerceAtLeast(0L),
                                "clientCreatedAtMs" to log.createdAtEpochMs.coerceAtLeast(0L),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        uploadedCount += 1
                    }
                    newlySyncedLogIds.add(log.id)
                }
                if (newlySyncedLogIds.isNotEmpty()) {
                    withContext(Dispatchers.IO) { learningDao.markStudySessionLogsSynced(newlySyncedLogIds) }
                }
            }

            // Update or Create UserProfile last so lastSyncedCount reflects total synced items
            val latestPrefs = prefsStore.preferencesFlow.first()
            val validMarks = if (latestPrefs.defaultMarks.marks in listOf(2, 3, 5, 10, 15)) {
                latestPrefs.defaultMarks.marks.toLong()
            } else {
                5L
            }
            val safeYearId = latestPrefs.activeYearId.ifBlank { "year_3" }.take(40)
            val safeName = latestPrefs.studentName.trim().ifBlank {
                auth.currentUser?.displayName?.trim().orEmpty()
            }.take(100)
            currentPath = userDocRef.path
            if (remoteProfileSnap.exists()) {
                currentOp = OperationType.UPDATE
                userDocRef.update(
                    mapOf(
                        "studentName" to safeName,
                        "universityName" to latestPrefs.universityName.trim().take(120),
                        "activeYearId" to safeYearId,
                        "dailyTargetHours" to latestPrefs.dailyTargetHours.coerceIn(1, 16).toLong(),
                        "defaultMarks" to validMarks,
                        "preferredLevel" to latestPrefs.preferredLevel.level.coerceIn(1, 3).toLong(),
                        "themeMode" to latestPrefs.themeMode.name,
                        "examCountdownLabel" to latestPrefs.examCountdownLabel.trim().take(100),
                        "onboardingCompleted" to latestPrefs.onboardingCompleted,
                        "lastSyncedCount" to uploadedCount.coerceIn(0, 100_000).toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                currentOp = OperationType.CREATE
                userDocRef.set(
                    mapOf(
                        "userId" to userId,
                        "studentName" to safeName,
                        "universityName" to latestPrefs.universityName.trim().take(120),
                        "activeYearId" to safeYearId,
                        "dailyTargetHours" to latestPrefs.dailyTargetHours.coerceIn(1, 16).toLong(),
                        "defaultMarks" to validMarks,
                        "preferredLevel" to latestPrefs.preferredLevel.level.coerceIn(1, 3).toLong(),
                        "themeMode" to latestPrefs.themeMode.name,
                        "examCountdownLabel" to latestPrefs.examCountdownLabel.trim().take(100),
                        "onboardingCompleted" to latestPrefs.onboardingCompleted,
                        "lastSyncedCount" to uploadedCount.coerceIn(0, 100_000).toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val summary = CloudSyncSummary(
                isSyncing = false,
                uploadedCount = uploadedCount,
                pulledCount = pulledCount,
                lastSyncEpochMs = System.currentTimeMillis(),
                statusMessage = "Synced $uploadedCount local items and merged $pulledCount cloud items."
            )
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(e)
        }
    }
}
