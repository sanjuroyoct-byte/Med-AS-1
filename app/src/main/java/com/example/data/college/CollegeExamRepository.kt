package com.example.data.college

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.safeFirestoreDocId
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminRoleType
import com.example.domain.model.CollegeAcademicYearItem
import com.example.domain.model.CollegeBatchItem
import com.example.domain.model.CollegeEnrollmentItem
import com.example.domain.model.CollegeExamSubjectItem
import com.example.domain.model.CollegeExamType
import com.example.domain.model.CollegeExaminationItem
import com.example.domain.model.CollegeItem
import com.example.domain.model.CollegePracticeTestItem
import com.example.domain.model.CollegeStudentProgressItem
import com.example.domain.model.CollegeSyllabusDocItem
import com.example.domain.model.CollegeSyllabusNodeItem
import com.example.domain.model.SyllabusDifficulty
import com.example.domain.model.SyllabusDocType
import com.example.domain.model.SyllabusExtractionStatus
import com.google.firebase.Firebase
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

class CollegeExamRepository(
    private val context: Context,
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

    private fun isBootstrappedSuperAdminUser(): Boolean {
        val user = auth.currentUser ?: return false
        val email = user.email?.trim()?.lowercase() ?: return false
        return user.isEmailVerified && email in BOOTSTRAP_ADMIN_EMAILS
    }

    fun observeAdminAccess(uid: String): Flow<AdminAccessState> {
        if (uid.isBlank()) return flowOf(AdminAccessState())
        val path = "admins/$uid"
        val bootstrapped = isBootstrappedSuperAdminUser()
        return db.collection("admins").document(uid)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) {
                    if (bootstrapped) {
                        AdminAccessState(
                            uid = uid,
                            email = auth.currentUser?.email,
                            isAdmin = true,
                            role = AdminRoleType.SUPER_ADMIN,
                            assignedCollegeIds = emptyList(),
                            statusNote = "Verified Super Admin"
                        )
                    } else {
                        AdminAccessState(
                            uid = uid,
                            email = auth.currentUser?.email,
                            isAdmin = false,
                            statusNote = "Standard Student Account"
                        )
                    }
                } else {
                    val data = snap.data.orEmpty()
                    val active = data["active"] as? Boolean ?: false
                    val role = AdminRoleType.fromRaw(data["role"] as? String)
                    val colleges = (data["assignedCollegeIds"] as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    val effectiveAdmin = (active && role != null) || bootstrapped
                    val effectiveRole = if (active && role != null) role else if (bootstrapped) AdminRoleType.SUPER_ADMIN else null
                    AdminAccessState(
                        uid = uid,
                        email = data["email"] as? String ?: auth.currentUser?.email,
                        isAdmin = effectiveAdmin,
                        role = effectiveRole,
                        assignedCollegeIds = colleges,
                        statusNote = if (effectiveAdmin && effectiveRole != null) "${effectiveRole.label} Verified" else "Inactive Admin Role"
                    )
                }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.GET, path) }
                emit(
                    if (bootstrapped) {
                        AdminAccessState(
                            uid = uid,
                            email = auth.currentUser?.email,
                            isAdmin = true,
                            role = AdminRoleType.SUPER_ADMIN,
                            statusNote = "Verified Super Admin (Offline)"
                        )
                    } else {
                        AdminAccessState(
                            uid = uid,
                            email = auth.currentUser?.email,
                            isAdmin = false,
                            statusNote = fsErr?.localizedMessage ?: "Admin verification unavailable"
                        )
                    }
                )
            }
    }

    fun observeStudentEnrollments(uid: String): Flow<List<CollegeEnrollmentItem>> {
        if (uid.isBlank()) return flowOf(emptyList())
        val path = "collegeEnrollments"
        return db.collection(path)
            .whereEqualTo("studentUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeEnrollmentItem(
                        id = doc.id,
                        studentUid = d["studentUid"] as? String ?: return@mapNotNull null,
                        studentEmail = d["studentEmail"] as? String ?: "",
                        studentName = d["studentName"] as? String ?: "",
                        collegeId = d["collegeId"] as? String ?: return@mapNotNull null,
                        collegeName = d["collegeName"] as? String ?: "Medical College",
                        academicYearId = d["academicYearId"] as? String ?: "year_3",
                        batchId = d["batchId"] as? String ?: "",
                        assignedExamIds = stringList(d["assignedExamIds"]),
                        adminUids = stringList(d["adminUids"]),
                        status = d["status"] as? String ?: "ACTIVE",
                        createdByUid = d["createdByUid"] as? String ?: ""
                    )
                }.filter { it.status == "ACTIVE" }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, path) }
                emit(emptyList())
            }
    }

    fun observeOpenCatalogColleges(): Flow<List<CollegeItem>> {
        val path = "colleges"
        return db.collection(path)
            .whereEqualTo("openCatalog", true)
            .whereEqualTo("active", true)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { docToCollege(it.id, it.data) } }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, path) }
                emit(emptyList())
            }
    }

    fun observeAdminManagedColleges(adminUid: String): Flow<List<CollegeItem>> {
        if (adminUid.isBlank()) return flowOf(emptyList())
        val path = "colleges"
        return db.collection(path)
            .whereArrayContains("adminUids", adminUid)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { docToCollege(it.id, it.data) } }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, path) }
                emit(emptyList())
            }
    }

    fun observeAvailableCollegesForStudent(uid: String): Flow<List<CollegeItem>> {
        return combine(
            observeOpenCatalogColleges(),
            observeStudentEnrollments(uid)
        ) { openList, enrollments ->
            val byId = LinkedHashMap<String, CollegeItem>()
            openList.forEach { byId[it.id] = it }
            enrollments.forEach { enroll ->
                if (enroll.collegeId !in byId) {
                    byId[enroll.collegeId] = CollegeItem(
                        id = enroll.collegeId,
                        name = enroll.collegeName,
                        shortCode = enroll.collegeName.take(6).uppercase(),
                        universityName = "Enrolled College",
                        openCatalog = false,
                        active = true,
                        adminUids = enroll.adminUids
                    )
                }
            }
            byId.values.toList()
        }
    }

    suspend fun fetchCollegeDetail(collegeId: String): Result<CollegeItem?> {
        val path = "colleges/$collegeId"
        return try {
            requireUid()
            val snap = db.document(path).get().await()
            Result.success(if (snap.exists()) docToCollege(snap.id, snap.data) else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun selfEnrollInOpenCollege(
        college: CollegeItem,
        studentName: String,
        academicYearId: String,
        batchId: String
    ): Result<Unit> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val memberPath = "colleges/${college.id}/members/$uid"
        val enrollId = safeFirestoreDocId("${college.id}_$uid")
        val enrollPath = "collegeEnrollments/$enrollId"
        return try {
            val safeYear = academicYearId.ifBlank { "year_3" }.take(64)
            val safeBatch = batchId.ifBlank { "batch_default" }.take(64)
            val safeName = studentName.ifBlank { auth.currentUser?.displayName ?: "MBBS Student" }.take(100)

            db.document(memberPath).set(
                mapOf(
                    "studentUid" to uid,
                    "studentName" to safeName,
                    "academicYearId" to safeYear,
                    "batchId" to safeBatch,
                    "status" to "ACTIVE",
                    "assignedExamIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val enrollPayload = mapOf(
                "studentUid" to uid,
                "studentEmail" to auth.currentUser?.email?.take(160),
                "studentName" to safeName,
                "collegeId" to college.id,
                "collegeName" to college.name.take(160),
                "academicYearId" to safeYear,
                "batchId" to safeBatch,
                "assignedExamIds" to emptyList<String>(),
                "adminUids" to college.adminUids.take(20),
                "status" to "ACTIVE",
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.document(enrollPath).set(enrollPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, enrollPath)
            Result.failure(e)
        }
    }

    fun observeAcademicYears(collegeId: String, adminUid: String?): Flow<List<CollegeAcademicYearItem>> {
        if (collegeId.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("academicYears")
        val query = if (!adminUid.isNullOrBlank()) col.whereArrayContains("adminUids", adminUid) else col
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeAcademicYearItem(
                        id = doc.id,
                        collegeId = collegeId,
                        title = d["title"] as? String ?: return@mapNotNull null,
                        yearOrder = (d["yearOrder"] as? Number)?.toInt() ?: 1,
                        adminUids = stringList(d["adminUids"])
                    )
                }.sortedBy { it.yearOrder }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, "colleges/$collegeId/academicYears") }
                emit(emptyList())
            }
    }

    fun observeBatches(collegeId: String, adminUid: String?): Flow<List<CollegeBatchItem>> {
        if (collegeId.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("batches")
        val query = if (!adminUid.isNullOrBlank()) col.whereArrayContains("adminUids", adminUid) else col
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeBatchItem(
                        id = doc.id,
                        collegeId = collegeId,
                        academicYearId = d["academicYearId"] as? String ?: "year_3",
                        name = d["name"] as? String ?: return@mapNotNull null,
                        admissionYear = (d["admissionYear"] as? Number)?.toInt() ?: 2022,
                        adminUids = stringList(d["adminUids"])
                    )
                }.sortedByDescending { it.admissionYear }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, "colleges/$collegeId/batches") }
                emit(emptyList())
            }
    }

    fun observeExaminations(collegeId: String, adminUid: String?): Flow<List<CollegeExaminationItem>> {
        if (collegeId.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("examinations")
        val query = if (!adminUid.isNullOrBlank()) {
            col.whereArrayContains("collegeAdminUids", adminUid)
        } else {
            col.whereEqualTo("published", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeExaminationItem(
                        id = doc.id,
                        collegeId = collegeId,
                        academicYearId = d["academicYearId"] as? String ?: "year_3",
                        batchId = d["batchId"] as? String ?: "",
                        examType = CollegeExamType.fromRaw(d["examType"] as? String),
                        title = d["title"] as? String ?: return@mapNotNull null,
                        startDateEpochDay = (d["startDateEpochDay"] as? Number)?.toLong() ?: 0L,
                        endDateEpochDay = (d["endDateEpochDay"] as? Number)?.toLong() ?: 0L,
                        circularSummary = d["circularSummary"] as? String ?: "",
                        published = d["published"] as? Boolean ?: false,
                        collegeAdminUids = stringList(d["collegeAdminUids"])
                    )
                }.sortedBy { it.startDateEpochDay }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, "colleges/$collegeId/examinations") }
                emit(emptyList())
            }
    }

    fun observeExamSubjects(collegeId: String, examId: String, adminUid: String?): Flow<List<CollegeExamSubjectItem>> {
        if (collegeId.isBlank() || examId.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("examinations")
            .document(examId).collection("subjects")
        val query = if (!adminUid.isNullOrBlank()) {
            col.whereArrayContains("collegeAdminUids", adminUid)
        } else {
            col.whereEqualTo("published", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeExamSubjectItem(
                        id = doc.id,
                        collegeId = collegeId,
                        examId = examId,
                        subjectId = d["subjectId"] as? String ?: doc.id,
                        subjectName = d["subjectName"] as? String ?: return@mapNotNull null,
                        examDateEpochDay = (d["examDateEpochDay"] as? Number)?.toLong() ?: 0L,
                        maxMarks = (d["maxMarks"] as? Number)?.toInt() ?: 100,
                        published = d["published"] as? Boolean ?: false,
                        verified = d["verified"] as? Boolean ?: false,
                        collegeAdminUids = stringList(d["collegeAdminUids"])
                    )
                }.sortedBy { it.examDateEpochDay }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, col.path) }
                emit(emptyList())
            }
    }

    fun observeSyllabusDocs(collegeId: String, examId: String, adminUid: String?): Flow<List<CollegeSyllabusDocItem>> {
        if (collegeId.isBlank() || examId.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("examinations")
            .document(examId).collection("syllabusDocs")
        val query = if (!adminUid.isNullOrBlank()) {
            col.whereArrayContains("collegeAdminUids", adminUid)
        } else {
            col.whereEqualTo("published", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeSyllabusDocItem(
                        id = doc.id,
                        collegeId = collegeId,
                        examId = examId,
                        docType = SyllabusDocType.fromRaw(d["docType"] as? String),
                        documentName = d["documentName"] as? String ?: "Document",
                        sourceLabel = d["sourceLabel"] as? String ?: "Official College Circular",
                        storagePath = d["storagePath"] as? String ?: "",
                        downloadUrl = d["downloadUrl"] as? String ?: "",
                        extractionStatus = SyllabusExtractionStatus.fromRaw(d["extractionStatus"] as? String),
                        extractedPreviewText = d["extractedPreviewText"] as? String ?: "",
                        published = d["published"] as? Boolean ?: false,
                        uploadedByUid = d["uploadedByUid"] as? String ?: "",
                        uploadedAtEpochMs = (d["uploadedAtEpochMs"] as? Number)?.toLong() ?: 0L,
                        collegeAdminUids = stringList(d["collegeAdminUids"])
                    )
                }.sortedByDescending { it.uploadedAtEpochMs }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, col.path) }
                emit(emptyList())
            }
    }

    fun observeSyllabusNodes(collegeId: String, examId: String, adminUid: String?): Flow<List<CollegeSyllabusNodeItem>> {
        if (collegeId.isBlank() || examId.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("examinations")
            .document(examId).collection("syllabusNodes")
        val query = if (!adminUid.isNullOrBlank()) {
            col.whereArrayContains("collegeAdminUids", adminUid)
        } else {
            col.whereEqualTo("published", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeSyllabusNodeItem(
                        id = doc.id,
                        collegeId = collegeId,
                        examId = examId,
                        subjectId = d["subjectId"] as? String ?: "",
                        subjectName = d["subjectName"] as? String ?: "Subject",
                        chapterTitle = d["chapterTitle"] as? String ?: "Unit",
                        topicTitle = d["topicTitle"] as? String ?: return@mapNotNull null,
                        subtopicTitle = d["subtopicTitle"] as? String ?: "",
                        difficulty = SyllabusDifficulty.fromRaw(d["difficulty"] as? String),
                        estimatedMinutes = (d["estimatedMinutes"] as? Number)?.toInt() ?: 45,
                        orderIndex = (d["orderIndex"] as? Number)?.toInt() ?: 0,
                        sourceDocId = d["sourceDocId"] as? String ?: "",
                        verified = d["verified"] as? Boolean ?: false,
                        published = d["published"] as? Boolean ?: false,
                        mappedTmQuestionIds = stringList(d["mappedTmQuestionIds"]),
                        collegeAdminUids = stringList(d["collegeAdminUids"])
                    )
                }.sortedWith(compareBy({ it.subjectName }, { it.orderIndex }, { it.chapterTitle }))
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, col.path) }
                emit(emptyList())
            }
    }

    fun observePracticeTests(collegeId: String, examId: String, adminUid: String?): Flow<List<CollegePracticeTestItem>> {
        if (collegeId.isBlank() || examId.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("examinations")
            .document(examId).collection("practiceTests")
        val query = if (!adminUid.isNullOrBlank()) {
            col.whereArrayContains("collegeAdminUids", adminUid)
        } else {
            col.whereEqualTo("published", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegePracticeTestItem(
                        id = doc.id,
                        collegeId = collegeId,
                        examId = examId,
                        title = d["title"] as? String ?: return@mapNotNull null,
                        subjectName = d["subjectName"] as? String ?: "MBBS",
                        durationMinutes = (d["durationMinutes"] as? Number)?.toInt() ?: 60,
                        totalMarks = (d["totalMarks"] as? Number)?.toInt() ?: 50,
                        questionIds = stringList(d["questionIds"]),
                        published = d["published"] as? Boolean ?: false,
                        collegeAdminUids = stringList(d["collegeAdminUids"])
                    )
                }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, col.path) }
                emit(emptyList())
            }
    }

    fun observeCollegeStudentProgress(collegeId: String, adminUid: String): Flow<List<CollegeStudentProgressItem>> {
        if (collegeId.isBlank() || adminUid.isBlank()) return flowOf(emptyList())
        val col = db.collection("colleges").document(collegeId).collection("studentProgress")
        return col.whereArrayContains("collegeAdminUids", adminUid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val d = doc.data ?: return@mapNotNull null
                    CollegeStudentProgressItem(
                        studentUid = d["studentUid"] as? String ?: doc.id,
                        studentName = d["studentName"] as? String ?: "Student",
                        academicYearId = d["academicYearId"] as? String ?: "",
                        batchId = d["batchId"] as? String ?: "",
                        completedTopicsCount = (d["completedTopicsCount"] as? Number)?.toInt() ?: 0,
                        totalTopicsCount = (d["totalTopicsCount"] as? Number)?.toInt() ?: 0,
                        completedQuestionsCount = (d["completedQuestionsCount"] as? Number)?.toInt() ?: 0,
                        writtenAnswersCount = (d["writtenAnswersCount"] as? Number)?.toInt() ?: 0,
                        studyMinutesLogged = (d["studyMinutesLogged"] as? Number)?.toInt() ?: 0
                    )
                }
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                fsErr?.let { handleFirestoreError(it, OperationType.LIST, col.path) }
                emit(emptyList())
            }
    }

    // --- ADMIN MUTATIONS ---

    suspend fun createOrUpdateCollege(
        existingCollegeId: String?,
        name: String,
        shortCode: String,
        universityName: String,
        city: String,
        openCatalog: Boolean
    ): Result<String> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val docId = existingCollegeId?.takeIf { it.isNotBlank() }?.let(::safeFirestoreDocId)
            ?: "col_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$docId"
        return try {
            val cleanName = name.trim().ifBlank { throw IllegalArgumentException("College name is required.") }.take(160)
            val cleanCode = shortCode.trim().ifBlank { throw IllegalArgumentException("Short code is required.") }.uppercase().take(24)
            val cleanUni = universityName.trim().ifBlank { "Health University" }.take(160)
            if (existingCollegeId == null) {
                db.document(path).set(
                    mapOf(
                        "name" to cleanName,
                        "shortCode" to cleanCode,
                        "universityName" to cleanUni,
                        "city" to city.trim().take(80),
                        "openCatalog" to openCatalog,
                        "active" to true,
                        "adminUids" to listOf(uid),
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.document(path).update(
                    mapOf(
                        "name" to cleanName,
                        "shortCode" to cleanCode,
                        "universityName" to cleanUni,
                        "city" to city.trim().take(80),
                        "openCatalog" to openCatalog,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createAcademicYear(
        collegeId: String,
        title: String,
        yearOrder: Int,
        adminUids: List<String>
    ): Result<String> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val id = "yr_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$collegeId/academicYears/$id"
        return try {
            val cleanTitle = title.trim().ifBlank { throw IllegalArgumentException("Academic year title required.") }.take(100)
            val owners = (adminUids + uid).distinct().take(20)
            db.document(path).set(
                mapOf(
                    "collegeId" to collegeId,
                    "title" to cleanTitle,
                    "yearOrder" to yearOrder.coerceIn(1, 10),
                    "adminUids" to owners,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createBatch(
        collegeId: String,
        academicYearId: String,
        name: String,
        admissionYear: Int,
        adminUids: List<String>
    ): Result<String> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val id = "batch_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$collegeId/batches/$id"
        return try {
            val cleanName = name.trim().ifBlank { throw IllegalArgumentException("Batch name required.") }.take(100)
            val owners = (adminUids + uid).distinct().take(20)
            db.document(path).set(
                mapOf(
                    "collegeId" to collegeId,
                    "academicYearId" to academicYearId.ifBlank { "year_3" }.take(64),
                    "name" to cleanName,
                    "admissionYear" to admissionYear.coerceIn(1990, 2100),
                    "adminUids" to owners,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveExamination(
        existingExamId: String?,
        collegeId: String,
        academicYearId: String,
        batchId: String,
        examType: CollegeExamType,
        title: String,
        startDateEpochDay: Long,
        endDateEpochDay: Long,
        circularSummary: String,
        published: Boolean,
        adminUids: List<String>
    ): Result<String> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val examId = existingExamId?.takeIf { it.isNotBlank() }?.let(::safeFirestoreDocId)
            ?: "exam_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$collegeId/examinations/$examId"
        return try {
            val cleanTitle = title.trim().ifBlank { throw IllegalArgumentException("Examination title required.") }.take(160)
            val safeStart = startDateEpochDay.coerceAtLeast(0L)
            val safeEnd = endDateEpochDay.coerceAtLeast(safeStart)
            val owners = (adminUids + uid).distinct().take(20)
            if (existingExamId == null) {
                db.document(path).set(
                    mapOf(
                        "collegeId" to collegeId,
                        "academicYearId" to academicYearId.ifBlank { "year_3" }.take(64),
                        "batchId" to batchId.ifBlank { "batch_default" }.take(64),
                        "examType" to examType.name,
                        "title" to cleanTitle,
                        "startDateEpochDay" to safeStart,
                        "endDateEpochDay" to safeEnd,
                        "circularSummary" to circularSummary.trim().take(4000),
                        "published" to published,
                        "collegeAdminUids" to owners,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.document(path).update(
                    mapOf(
                        "academicYearId" to academicYearId.ifBlank { "year_3" }.take(64),
                        "batchId" to batchId.ifBlank { "batch_default" }.take(64),
                        "examType" to examType.name,
                        "title" to cleanTitle,
                        "startDateEpochDay" to safeStart,
                        "endDateEpochDay" to safeEnd,
                        "circularSummary" to circularSummary.trim().take(4000),
                        "published" to published,
                        "collegeAdminUids" to owners,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(examId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveExamSubject(
        collegeId: String,
        examId: String,
        subjectId: String,
        subjectName: String,
        examDateEpochDay: Long,
        maxMarks: Int,
        published: Boolean,
        verified: Boolean,
        adminUids: List<String>
    ): Result<String> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val docId = safeFirestoreDocId(subjectId)
        val path = "colleges/$collegeId/examinations/$examId/subjects/$docId"
        return try {
            val owners = (adminUids + uid).distinct().take(20)
            val snap = db.document(path).get().await()
            if (snap.exists()) {
                db.document(path).update(
                    mapOf(
                        "subjectId" to docId,
                        "subjectName" to subjectName.trim().take(100),
                        "examDateEpochDay" to examDateEpochDay.coerceAtLeast(0L),
                        "maxMarks" to maxMarks.coerceIn(10, 500),
                        "published" to published,
                        "verified" to verified,
                        "collegeAdminUids" to owners,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.document(path).set(
                    mapOf(
                        "collegeId" to collegeId,
                        "examId" to examId,
                        "subjectId" to docId,
                        "subjectName" to subjectName.trim().take(100),
                        "examDateEpochDay" to examDateEpochDay.coerceAtLeast(0L),
                        "maxMarks" to maxMarks.coerceIn(10, 500),
                        "published" to published,
                        "verified" to verified,
                        "collegeAdminUids" to owners,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadOfficialSyllabusDocument(
        collegeId: String,
        examId: String,
        docType: SyllabusDocType,
        sourceLabel: String,
        fileUri: Uri?,
        documentNameOverride: String,
        extractionStatus: SyllabusExtractionStatus,
        extractedPreviewText: String,
        published: Boolean,
        adminUids: List<String>
    ): Result<Pair<String, String?>> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val docId = "doc_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$collegeId/examinations/$examId/syllabusDocs/$docId"
        val cleanName = documentNameOverride.trim().ifBlank { "Official_${docType.name}.pdf" }.take(200)
        var storagePath = ""
        var downloadUrl = ""
        var storageNotice: String? = null

        if (fileUri != null) {
            val safeFileName = safeFirestoreDocId(cleanName)
            storagePath = "colleges/$collegeId/syllabusDocs/$docId/$safeFileName"
            // Persist local copy first so admin/device preview always succeeds offline too
            withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(appContext.filesDir, "college_syllabus_docs/$collegeId").apply { mkdirs() }
                    val localFile = File(dir, "${docId}_$safeFileName")
                    appContext.contentResolver.openInputStream(fileUri)?.use { input ->
                        FileOutputStream(localFile).use { output -> input.copyTo(output) }
                    }
                }
            }
            val storageRef = storage?.reference?.child(storagePath)
            if (storageRef != null) {
                runCatching {
                    storageRef.putFile(fileUri).await()
                    downloadUrl = storageRef.downloadUrl.await().toString()
                }.onFailure { err ->
                    Log.w(TAG, "Firebase Storage upload skipped/unavailable; metadata preserved in Firestore", err)
                    storageNotice = "Document metadata & extracted text synced to Firestore; enable Firebase Storage bucket in Firebase Console for cloud PDF hosting."
                }
            }
        }

        return try {
            val owners = (adminUids + uid).distinct().take(20)
            val payload = mapOf(
                "collegeId" to collegeId,
                "examId" to examId,
                "docType" to docType.name,
                "documentName" to cleanName,
                "sourceLabel" to sourceLabel.trim().ifBlank { "Official College Notice" }.take(200),
                "storagePath" to storagePath.takeIf { it.isNotBlank() },
                "downloadUrl" to downloadUrl.takeIf { it.isNotBlank() },
                "extractionStatus" to extractionStatus.name,
                "extractedPreviewText" to extractedPreviewText.take(20_000),
                "published" to published,
                "uploadedByUid" to uid,
                "uploadedAtEpochMs" to System.currentTimeMillis(),
                "collegeAdminUids" to owners,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.document(path).set(payload).await()
            Result.success(docId to storageNotice)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSyllabusNode(
        existingNodeId: String?,
        collegeId: String,
        examId: String,
        subjectId: String,
        subjectName: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        difficulty: SyllabusDifficulty,
        estimatedMinutes: Int,
        orderIndex: Int,
        sourceDocId: String?,
        verified: Boolean,
        published: Boolean,
        mappedTmQuestionIds: List<String>,
        adminUids: List<String>
    ): Result<String> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val nodeId = existingNodeId?.takeIf { it.isNotBlank() }?.let(::safeFirestoreDocId)
            ?: "node_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$collegeId/examinations/$examId/syllabusNodes/$nodeId"
        return try {
            val owners = (adminUids + uid).distinct().take(20)
            val cleanTopic = topicTitle.trim().ifBlank { throw IllegalArgumentException("Topic title required.") }.take(300)
            if (existingNodeId == null) {
                val payload = mapOf(
                    "collegeId" to collegeId,
                    "examId" to examId,
                    "subjectId" to safeFirestoreDocId(subjectId).take(64),
                    "subjectName" to subjectName.trim().ifBlank { "Subject" }.take(100),
                    "chapterTitle" to chapterTitle.trim().ifBlank { "Unit 1" }.take(200),
                    "topicTitle" to cleanTopic,
                    "subtopicTitle" to subtopicTitle.trim().takeIf { it.isNotEmpty() }?.take(300),
                    "difficulty" to difficulty.name,
                    "estimatedMinutes" to estimatedMinutes.coerceIn(5, 600),
                    "orderIndex" to orderIndex.coerceIn(0, 50_000),
                    "sourceDocId" to sourceDocId?.takeIf { it.isNotBlank() }?.take(128),
                    "verified" to verified,
                    "published" to published,
                    "mappedTmQuestionIds" to mappedTmQuestionIds.take(40),
                    "collegeAdminUids" to owners,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                db.document(path).set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "subjectId" to safeFirestoreDocId(subjectId).take(64),
                    "subjectName" to subjectName.trim().ifBlank { "Subject" }.take(100),
                    "chapterTitle" to chapterTitle.trim().ifBlank { "Unit 1" }.take(200),
                    "topicTitle" to cleanTopic,
                    "difficulty" to difficulty.name,
                    "estimatedMinutes" to estimatedMinutes.coerceIn(5, 600),
                    "orderIndex" to orderIndex.coerceIn(0, 50_000),
                    "verified" to verified,
                    "published" to published,
                    "mappedTmQuestionIds" to mappedTmQuestionIds.take(40),
                    "collegeAdminUids" to owners,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (subtopicTitle.trim().isNotEmpty()) updates["subtopicTitle"] = subtopicTitle.trim().take(300)
                if (!sourceDocId.isNullOrBlank()) updates["sourceDocId"] = sourceDocId.take(128)
                db.document(path).update(updates).await()
            }
            Result.success(nodeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSyllabusNode(collegeId: String, examId: String, nodeId: String): Result<Unit> {
        val path = "colleges/$collegeId/examinations/$examId/syllabusNodes/$nodeId"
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

    suspend fun savePracticeTest(
        collegeId: String,
        examId: String,
        title: String,
        subjectName: String,
        durationMinutes: Int,
        totalMarks: Int,
        questionIds: List<String>,
        published: Boolean,
        adminUids: List<String>
    ): Result<String> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val id = "ptest_${UUID.randomUUID().toString().take(8)}"
        val path = "colleges/$collegeId/examinations/$examId/practiceTests/$id"
        return try {
            val owners = (adminUids + uid).distinct().take(20)
            db.document(path).set(
                mapOf(
                    "collegeId" to collegeId,
                    "examId" to examId,
                    "title" to title.trim().ifBlank { "Internal Practice Test" }.take(200),
                    "subjectName" to subjectName.trim().ifBlank { "MBBS" }.take(100),
                    "durationMinutes" to durationMinutes.coerceIn(5, 360),
                    "totalMarks" to totalMarks.coerceIn(5, 500),
                    "questionIds" to questionIds.take(60),
                    "published" to published,
                    "collegeAdminUids" to owners,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun assignStudentUidToCollege(
        college: CollegeItem,
        studentUid: String,
        studentEmail: String,
        studentName: String,
        academicYearId: String,
        batchId: String,
        assignedExamIds: List<String>
    ): Result<Unit> {
        val adminUid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val cleanUid = safeFirestoreDocId(studentUid.trim())
        val enrollId = safeFirestoreDocId("${college.id}_$cleanUid")
        val memberPath = "colleges/${college.id}/members/$cleanUid"
        val enrollPath = "collegeEnrollments/$enrollId"
        return try {
            val owners = (college.adminUids + adminUid).distinct().take(20)
            db.document(memberPath).set(
                mapOf(
                    "studentUid" to cleanUid,
                    "studentName" to studentName.trim().ifBlank { "Student" }.take(100),
                    "academicYearId" to academicYearId.ifBlank { "year_3" }.take(64),
                    "batchId" to batchId.ifBlank { "batch_default" }.take(64),
                    "status" to "ACTIVE",
                    "assignedExamIds" to assignedExamIds.take(40),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val enrollPayload = mapOf(
                "studentUid" to cleanUid,
                "studentEmail" to studentEmail.trim().takeIf { it.isNotEmpty() }?.take(160),
                "studentName" to studentName.trim().ifBlank { "Student" }.take(100),
                "collegeId" to college.id,
                "collegeName" to college.name.take(160),
                "academicYearId" to academicYearId.ifBlank { "year_3" }.take(64),
                "batchId" to batchId.ifBlank { "batch_default" }.take(64),
                "assignedExamIds" to assignedExamIds.take(40),
                "adminUids" to owners,
                "status" to "ACTIVE",
                "createdByUid" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.document(enrollPath).set(enrollPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, enrollPath)
            Result.failure(e)
        }
    }

    suspend fun syncStudentProgressSummary(
        collegeId: String,
        collegeAdminUids: List<String>,
        studentName: String,
        academicYearId: String,
        batchId: String,
        completedTopicsCount: Int,
        totalTopicsCount: Int,
        completedQuestionsCount: Int,
        writtenAnswersCount: Int,
        studyMinutesLogged: Int
    ): Result<Unit> {
        val uid = runCatching { requireUid() }.getOrElse { return Result.failure(it) }
        val path = "colleges/$collegeId/studentProgress/$uid"
        return try {
            val existing = db.document(path).get().await()
            if (existing.exists()) {
                db.document(path).update(
                    mapOf(
                        "studentName" to studentName.trim().take(100),
                        "academicYearId" to academicYearId.ifBlank { "year_3" }.take(64),
                        "batchId" to batchId.ifBlank { "batch_default" }.take(64),
                        "completedTopicsCount" to completedTopicsCount.coerceIn(0, 10_000),
                        "totalTopicsCount" to totalTopicsCount.coerceIn(0, 10_000),
                        "completedQuestionsCount" to completedQuestionsCount.coerceIn(0, 20_000),
                        "writtenAnswersCount" to writtenAnswersCount.coerceIn(0, 5_000),
                        "studyMinutesLogged" to studyMinutesLogged.coerceIn(0, 1_000_000),
                        "collegeAdminUids" to collegeAdminUids.take(20),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.document(path).set(
                    mapOf(
                        "studentUid" to uid,
                        "studentName" to studentName.trim().take(100),
                        "academicYearId" to academicYearId.ifBlank { "year_3" }.take(64),
                        "batchId" to batchId.ifBlank { "batch_default" }.take(64),
                        "completedTopicsCount" to completedTopicsCount.coerceIn(0, 10_000),
                        "totalTopicsCount" to totalTopicsCount.coerceIn(0, 10_000),
                        "completedQuestionsCount" to completedQuestionsCount.coerceIn(0, 20_000),
                        "writtenAnswersCount" to writtenAnswersCount.coerceIn(0, 5_000),
                        "studyMinutesLogged" to studyMinutesLogged.coerceIn(0, 1_000_000),
                        "collegeAdminUids" to collegeAdminUids.take(20),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun docToCollege(id: String, d: Map<String, Any>?): CollegeItem? {
        if (d == null) return null
        return CollegeItem(
            id = id,
            name = d["name"] as? String ?: return null,
            shortCode = d["shortCode"] as? String ?: "",
            universityName = d["universityName"] as? String ?: "",
            city = d["city"] as? String ?: "",
            openCatalog = d["openCatalog"] as? Boolean ?: false,
            active = d["active"] as? Boolean ?: true,
            adminUids = stringList(d["adminUids"]),
            createdByUid = d["createdByUid"] as? String ?: ""
        )
    }

    private fun stringList(raw: Any?): List<String> =
        (raw as? List<*>)?.mapNotNull { it as? String }.orEmpty()

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        private const val TAG = "CollegeExamRepo"
        const val PRIMARY_ADMIN_EMAIL = "shanmukhmajji01@gmail.com"
        val BOOTSTRAP_ADMIN_EMAILS = setOf(
            "shanmukhmajji01@gmail.com",
            "sanjuroyoct@gmail.com"
        )
    }
}
