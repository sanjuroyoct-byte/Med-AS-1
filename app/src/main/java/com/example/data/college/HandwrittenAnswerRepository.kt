package com.example.data.college

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.safeFirestoreDocId
import com.example.domain.model.AiHandwritingEvaluation
import com.example.domain.model.HandwrittenAnswerSubmissionItem
import com.example.domain.model.HandwrittenPageItem
import com.example.domain.model.HandwrittenSubmissionStatus
import com.example.domain.model.HumanAnswerEvaluation
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class HandwrittenAnswerRepository(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val appContext = context.applicationContext
    private val storage: FirebaseStorage? by lazy {
        runCatching { FirebaseStorage.getInstance() }.getOrNull()
    }

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Google Sign-In required.")

    suspend fun persistPageLocally(uri: Uri, submissionId: String, pageIndex: Int): Result<HandwrittenPageItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val mimeType = appContext.contentResolver.getType(uri)
                    ?: if (uri.toString().endsWith(".pdf", true)) "application/pdf" else "image/jpeg"
                val ext = when {
                    mimeType == "application/pdf" -> "pdf"
                    mimeType.contains("png") -> "png"
                    else -> "jpg"
                }
                val rawName = resolveDisplayName(uri) ?: "page_${pageIndex + 1}.$ext"
                val dir = File(appContext.filesDir, "handwritten_answers/$submissionId").apply { mkdirs() }
                val dest = File(dir, "p_${System.currentTimeMillis()}_${pageIndex}.$ext")
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Unable to read selected file.")

                HandwrittenPageItem(
                    pageOrder = pageIndex,
                    fileName = rawName.take(200),
                    mimeType = mimeType,
                    localUriString = Uri.fromFile(dest).toString()
                )
            }
        }

    fun observeStudentSubmissionsForColleges(
        collegeIds: List<String>,
        studentUid: String
    ): Flow<List<HandwrittenAnswerSubmissionItem>> {
        if (studentUid.isBlank() || collegeIds.isEmpty()) return flowOf(emptyList())
        val flows = collegeIds.distinct().map { cid ->
            val col = db.collection("colleges").document(cid).collection("answerSubmissions")
            col.whereEqualTo("studentUid", studentUid)
                .snapshots()
                .map { snap -> snap.documents.mapNotNull { docToSubmission(it.id, it.data) } }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    fsErr?.let { handleFirestoreError(it, OperationType.LIST, col.path) }
                    emit(emptyList())
                }
        }
        return combine(flows) { arrays ->
            arrays.flatMap { it }.sortedByDescending { it.updatedAtEpochMs }
        }
    }

    fun observeCollegeSubmissionsForAdmin(
        collegeId: String,
        adminUid: String
    ): Flow<List<HandwrittenAnswerSubmissionItem>> {
        if (collegeId.isBlank() || adminUid.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("answerSubmissions")
        return col.whereArrayContains("collegeAdminUids", adminUid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { docToSubmission(it.id, it.data) }
                    .sortedByDescending { it.updatedAtEpochMs }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, col.path) }
                emit(emptyList())
            }
    }

    suspend fun saveOrSubmitAnswer(
        existingSubmissionId: String?,
        collegeId: String,
        collegeAdminUids: List<String>,
        examId: String,
        subjectId: String,
        subjectName: String,
        chapterId: String,
        chapterTitle: String,
        topicTitle: String,
        questionId: String,
        questionText: String,
        questionType: String,
        maxMarks: Int,
        pages: List<HandwrittenPageItem>,
        studentNotes: String,
        aiEvaluation: AiHandwritingEvaluation?,
        submitForEvaluation: Boolean
    ): Result<Pair<String, String?>> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val user = auth.currentUser
        val submissionId = existingSubmissionId?.takeIf { it.isNotBlank() }?.let(::safeFirestoreDocId)
            ?: "sub_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$collegeId/answerSubmissions/$submissionId"

        if (submitForEvaluation && pages.isEmpty()) {
            return Result.failure(IllegalArgumentException("Attach at least 1 handwritten page or PDF before submitting."))
        }

        var storageNotice: String? = null
        val uploadedPages = pages.mapIndexed { idx, page ->
            val targetPath = page.storagePath.ifBlank {
                "colleges/$collegeId/answerSubmissions/$uid/$submissionId/${safeFirestoreDocId(page.fileName)}"
            }
            var resolvedUrl = page.downloadUrl
            if (resolvedUrl.isBlank() && page.localUriString.isNotBlank()) {
                val ref = storage?.reference?.child(targetPath)
                if (ref != null) {
                    runCatching {
                        ref.putFile(Uri.parse(page.localUriString)).await()
                        resolvedUrl = ref.downloadUrl.await().toString()
                    }.onFailure { err ->
                        Log.w(TAG, "Storage upload unavailable; local URI + Firestore metadata retained", err)
                        storageNotice = "Answer saved to Firestore & local device. Enable Firebase Storage bucket in Console to upload raw page photos across devices."
                    }
                }
            }
            page.copy(
                pageOrder = idx,
                storagePath = targetPath,
                downloadUrl = resolvedUrl
            )
        }

        val targetStatus = when {
            submitForEvaluation -> HandwrittenSubmissionStatus.SUBMITTED
            aiEvaluation != null -> HandwrittenSubmissionStatus.AI_FEEDBACK_AVAILABLE
            else -> HandwrittenSubmissionStatus.DRAFT
        }

        val pagesPayload = uploadedPages.take(25).map { p ->
            mapOf(
                "pageOrder" to p.pageOrder,
                "fileName" to p.fileName.take(200),
                "mimeType" to p.mimeType.take(80),
                "storagePath" to p.storagePath.take(400),
                "downloadUrl" to p.downloadUrl.take(1000),
                "localUriString" to p.localUriString.take(500)
            )
        }

        return try {
            val snap = db.document(path).get().await()
            val submittedMs = if (submitForEvaluation) System.currentTimeMillis() else null
            if (snap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "pages" to pagesPayload,
                    "status" to targetStatus.name,
                    "studentNotes" to studentNotes.trim().take(3000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (submittedMs != null) updates["submittedAtEpochMs"] = submittedMs
                aiEvaluation?.let { updates["aiEvaluation"] = aiEvalToMap(it) }
                db.document(path).update(updates).await()
            } else {
                val createMap = mutableMapOf<String, Any>(
                    "studentUid" to uid,
                    "studentName" to (user?.displayName?.ifBlank { "MBBS Student" } ?: "MBBS Student").take(100),
                    "collegeId" to collegeId,
                    "examId" to examId.ifBlank { "general_exam" }.take(128),
                    "subjectId" to subjectId.ifBlank { "subj_general" }.take(64),
                    "subjectName" to subjectName.ifBlank { "MBBS" }.take(100),
                    "chapterTitle" to chapterTitle.take(200),
                    "questionId" to questionId.take(128),
                    "questionText" to questionText.take(2500),
                    "questionType" to normalizeQuestionType(questionType),
                    "maxMarks" to maxMarks.coerceIn(1, 100),
                    "status" to targetStatus.name,
                    "pages" to pagesPayload,
                    "studentNotes" to studentNotes.trim().take(3000),
                    "collegeAdminUids" to collegeAdminUids.take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                user?.email?.takeIf { it.isNotBlank() }?.let { createMap["studentEmail"] = it.take(160) }
                chapterId.takeIf { it.isNotBlank() }?.let { createMap["chapterId"] = it.take(128) }
                topicTitle.takeIf { it.isNotBlank() }?.let { createMap["topicTitle"] = it.take(300) }
                if (submittedMs != null) createMap["submittedAtEpochMs"] = submittedMs
                aiEvaluation?.let { createMap["aiEvaluation"] = aiEvalToMap(it) }
                db.document(path).set(createMap).await()
            }
            Result.success(submissionId to storageNotice)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDraftSubmission(collegeId: String, submissionId: String): Result<Unit> {
        val path = "colleges/$collegeId/answerSubmissions/$submissionId"
        return try {
            requireUid()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markUnderEvaluation(collegeId: String, submissionId: String): Result<Unit> {
        val path = "colleges/$collegeId/answerSubmissions/$submissionId"
        return try {
            requireUid()
            db.document(path).update(
                mapOf(
                    "status" to HandwrittenSubmissionStatus.UNDER_EVALUATION.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitHumanEvaluation(
        collegeId: String,
        submissionId: String,
        maxMarks: Int,
        awardedMarks: Int,
        coveredPoints: List<String>,
        missingPoints: List<String>,
        incorrectStatements: List<String>,
        evaluatorComments: String,
        modelAnswer: String,
        improvementSuggestions: String,
        returnForRevision: Boolean
    ): Result<Unit> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val evaluatorName = (auth.currentUser?.displayName?.ifBlank { auth.currentUser?.email } ?: "Faculty Evaluator")
            .take(120)
        val path = "colleges/$collegeId/answerSubmissions/$submissionId"
        val targetStatus = if (returnForRevision) {
            HandwrittenSubmissionStatus.REVISION_REQUIRED
        } else {
            HandwrittenSubmissionStatus.EVALUATED
        }
        val evalMap = mapOf(
            "awardedMarks" to awardedMarks.coerceIn(0, maxMarks),
            "maxMarks" to maxMarks,
            "coveredPoints" to coveredPoints.map { it.trim() }.filter { it.isNotEmpty() }.take(40),
            "missingPoints" to missingPoints.map { it.trim() }.filter { it.isNotEmpty() }.take(40),
            "incorrectStatements" to incorrectStatements.map { it.trim() }.filter { it.isNotEmpty() }.take(40),
            "evaluatorComments" to evaluatorComments.trim().take(5000),
            "modelAnswer" to modelAnswer.trim().take(15_000),
            "improvementSuggestions" to improvementSuggestions.trim().take(5000),
            "evaluatorUid" to uid,
            "evaluatorName" to evaluatorName,
            "evaluatedAtEpochMs" to System.currentTimeMillis()
        )
        return try {
            db.document(path).update(
                mapOf(
                    "status" to targetStatus.name,
                    "humanEvaluation" to evalMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun aiEvalToMap(ai: AiHandwritingEvaluation): Map<String, Any> = mapOf(
        "isSuggestionOnly" to true,
        "extractedText" to ai.extractedText.take(20_000),
        "detectedConcepts" to ai.detectedConcepts.take(30),
        "coveredPoints" to ai.coveredPoints.take(30),
        "missingPoints" to ai.missingPoints.take(30),
        "factualErrors" to ai.factualErrors.take(30),
        "suggestions" to ai.suggestions.take(30),
        "suggestedIndicativeScore" to ai.suggestedIndicativeScore.coerceIn(0, 100),
        "evaluatedAtEpochMs" to ai.evaluatedAtEpochMs.coerceAtLeast(0L),
        "disclaimer" to ai.disclaimer.take(500)
    )

    private fun docToSubmission(id: String, d: Map<String, Any>?): HandwrittenAnswerSubmissionItem? {
        if (d == null) return null
        val rawPages = (d["pages"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            HandwrittenPageItem(
                pageOrder = (m["pageOrder"] as? Number)?.toInt() ?: 0,
                fileName = m["fileName"] as? String ?: "page.jpg",
                mimeType = m["mimeType"] as? String ?: "image/jpeg",
                storagePath = m["storagePath"] as? String ?: "",
                downloadUrl = m["downloadUrl"] as? String ?: "",
                localUriString = m["localUriString"] as? String ?: ""
            )
        }?.sortedBy { it.pageOrder }.orEmpty()

        val aiMap = d["aiEvaluation"] as? Map<*, *>
        val aiEval = aiMap?.let {
            AiHandwritingEvaluation(
                isSuggestionOnly = true,
                extractedText = it["extractedText"] as? String ?: "",
                detectedConcepts = strList(it["detectedConcepts"]),
                coveredPoints = strList(it["coveredPoints"]),
                missingPoints = strList(it["missingPoints"]),
                factualErrors = strList(it["factualErrors"]),
                suggestions = strList(it["suggestions"]),
                suggestedIndicativeScore = (it["suggestedIndicativeScore"] as? Number)?.toInt() ?: 0,
                evaluatedAtEpochMs = (it["evaluatedAtEpochMs"] as? Number)?.toLong() ?: 0L,
                disclaimer = it["disclaimer"] as? String
                    ?: "AI feedback is advisory only. Official marks are awarded solely by your college faculty evaluator."
            )
        }

        val humanMap = d["humanEvaluation"] as? Map<*, *>
        val humanEval = humanMap?.let {
            HumanAnswerEvaluation(
                awardedMarks = (it["awardedMarks"] as? Number)?.toInt() ?: 0,
                maxMarks = (it["maxMarks"] as? Number)?.toInt() ?: ((d["maxMarks"] as? Number)?.toInt() ?: 10),
                coveredPoints = strList(it["coveredPoints"]),
                missingPoints = strList(it["missingPoints"]),
                incorrectStatements = strList(it["incorrectStatements"]),
                evaluatorComments = it["evaluatorComments"] as? String ?: "",
                modelAnswer = it["modelAnswer"] as? String ?: "",
                improvementSuggestions = it["improvementSuggestions"] as? String ?: "",
                evaluatorUid = it["evaluatorUid"] as? String ?: "",
                evaluatorName = it["evaluatorName"] as? String ?: "Faculty Evaluator",
                evaluatedAtEpochMs = (it["evaluatedAtEpochMs"] as? Number)?.toLong() ?: 0L
            )
        }

        val updatedTs = (d["updatedAt"] as? Timestamp)?.toDate()?.time
            ?: (d["submittedAtEpochMs"] as? Number)?.toLong()
            ?: System.currentTimeMillis()

        return HandwrittenAnswerSubmissionItem(
            id = id,
            studentUid = d["studentUid"] as? String ?: return null,
            studentName = d["studentName"] as? String ?: "Student",
            studentEmail = d["studentEmail"] as? String ?: "",
            collegeId = d["collegeId"] as? String ?: return null,
            examId = d["examId"] as? String ?: "",
            subjectId = d["subjectId"] as? String ?: "",
            subjectName = d["subjectName"] as? String ?: "MBBS",
            chapterId = d["chapterId"] as? String ?: "",
            chapterTitle = d["chapterTitle"] as? String ?: "",
            topicTitle = d["topicTitle"] as? String ?: "",
            questionId = d["questionId"] as? String ?: "",
            questionText = d["questionText"] as? String ?: "",
            questionType = d["questionType"] as? String ?: "LAQ",
            maxMarks = (d["maxMarks"] as? Number)?.toInt() ?: 10,
            status = HandwrittenSubmissionStatus.fromRaw(d["status"] as? String),
            pages = rawPages,
            aiEvaluation = aiEval,
            humanEvaluation = humanEval,
            studentNotes = d["studentNotes"] as? String ?: "",
            submittedAtEpochMs = (d["submittedAtEpochMs"] as? Number)?.toLong(),
            updatedAtEpochMs = updatedTs,
            collegeAdminUids = strList(d["collegeAdminUids"])
        )
    }

    private fun normalizeQuestionType(raw: String): String = when (raw.uppercase()) {
        "LAQ" -> "LAQ"
        "SHORT_NOTE" -> "SHORT_NOTE"
        "VSAQ" -> "VSAQ"
        else -> "SAQ"
    }

    private fun strList(raw: Any?): List<String> =
        (raw as? List<*>)?.mapNotNull { it as? String }.orEmpty()

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx) else null
                } else null
            }
    }.getOrNull()

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "HandwrittenAnswerRepo"
    }
}
