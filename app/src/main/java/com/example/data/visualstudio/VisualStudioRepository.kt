package com.example.data.visualstudio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.local.MedAsDao
import com.example.domain.visualstudio.VisualDiagramAsset
import com.example.domain.visualstudio.VisualDiagramLabel
import com.example.domain.visualstudio.VisualDiagramSource
import com.example.domain.visualstudio.VisualStudioProgress
import com.example.domain.visualstudio.VisualStudioTopicPackage
import com.example.domain.visualstudio.VisualSubjectTrack
import com.example.domain.visualstudio.VisualSyllabusTopicOption
import com.example.domain.visualstudio.VisualWorkflowStatus
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class VisualStudioRepository(
    private val context: Context,
    private val dao: VisualStudioDao,
    private val syllabusDao: MedAsDao,
    private val aiGenerator: VisualStudioAiGenerator
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseFirestore.getInstance() else null
        }.getOrNull()
    }
    private val storage by lazy {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseStorage.getInstance() else null
        }.getOrNull()
    }
    private val auth by lazy {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth else null
        }.getOrNull()
    }

    suspend fun ensureCuratedSeedLoaded() = withContext(Dispatchers.IO) {
        val curatedEntities = VisualStudioSeedLibrary.curatedThirdYearPackages().map { it.toEntity(synced = true) }
        dao.insertPackagesIgnore(curatedEntities)
    }

    fun observeAllPackages(): Flow<List<VisualStudioTopicPackage>> =
        dao.observeAllPackages().map { list -> list.mapNotNull { it.toDomainOrNull() } }

    fun observePackageById(packageId: String): Flow<VisualStudioTopicPackage?> =
        dao.observePackageById(packageId).map { it?.toDomainOrNull() }

    fun observeStudentProgress(studentUid: String): Flow<Map<String, VisualStudioProgress>> =
        dao.observeProgressForStudent(studentUid).map { rows ->
            rows.associate { row ->
                row.packageId to VisualStudioProgress(
                    packageId = row.packageId,
                    studentUid = row.studentUid,
                    masteredFlashcardIds = decodeStringList(row.masteredFlashcardIdsJson).toSet(),
                    completedRecallQuestionIds = decodeStringList(row.completedRecallIdsJson).toSet(),
                    isTopicCompleted = row.isTopicCompleted,
                    lastStudiedAtEpochMs = row.lastStudiedAtEpochMs
                )
            }
        }

    /**
     * Loads real 3rd MBBS syllabus topics (ENT, Ophthalmology, PSM, FMT) directly from existing Room syllabus
     * so students and admins can generate or attach visual learning packages to exact syllabus topics & questions.
     */
    suspend fun loadThirdYearSyllabusOptions(subjectId: String): List<VisualSyllabusTopicOption> = withContext(Dispatchers.IO) {
        val chapters = syllabusDao.getChaptersBySubjectSync(subjectId)
        val subject = syllabusDao.getSubjectByIdSync(subjectId)
        val allSubjectQuestions = syllabusDao.getQuestionsBySubjectSync(subjectId)
        val questionsByChapter = allSubjectQuestions.groupBy { it.chapterId }
        val subjectName = subject?.name ?: VisualSubjectTrack.entries.firstOrNull { it.subjectId == subjectId }?.fullTitle ?: subjectId
        val result = mutableListOf<VisualSyllabusTopicOption>()

        for (chapter in chapters) {
            val questions = questionsByChapter[chapter.id].orEmpty()
            if (questions.isNotEmpty()) {
                questions.take(18).forEach { q ->
                    val shortTitle = q.originalText
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(110)
                    result.add(
                        VisualSyllabusTopicOption(
                            topicKey = buildPackageId(subjectId, chapter.id, q.id),
                            subjectId = subjectId,
                            subjectName = subjectName,
                            chapterId = chapter.id,
                            chapterTitle = chapter.title,
                            topicId = q.topicId ?: q.id,
                            topicTitle = shortTitle,
                            sampleQuestionId = q.id,
                            sampleQuestionText = q.originalText,
                            isHighYield = q.starCount >= 4
                        )
                    )
                }
            } else {
                result.add(
                    VisualSyllabusTopicOption(
                        topicKey = buildPackageId(subjectId, chapter.id, chapter.id),
                        subjectId = subjectId,
                        subjectName = subjectName,
                        chapterId = chapter.id,
                        chapterTitle = chapter.title,
                        topicId = chapter.id,
                        topicTitle = chapter.title,
                        isHighYield = false
                    )
                )
            }
        }
        result
    }

    suspend fun generateForTopicOption(
        option: VisualSyllabusTopicOption,
        publishImmediatelyAsAdmin: Boolean = false
    ): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val uid = auth?.currentUser?.uid.orEmpty()
        val generated = aiGenerator.generateVisualModule(
            packageId = option.topicKey,
            subjectId = option.subjectId,
            subjectName = option.subjectName,
            chapterId = option.chapterId,
            chapterTitle = option.chapterTitle,
            topicId = option.topicId,
            topicTitle = option.topicTitle,
            exactQuestionId = option.sampleQuestionId,
            exactQuestionText = option.sampleQuestionText,
            actorUid = uid
        )
        val finalPkg = if (publishImmediatelyAsAdmin) {
            generated.copy(workflowStatus = VisualWorkflowStatus.NEEDS_REVIEW)
        } else {
            generated
        }
        dao.upsertPackage(finalPkg.toEntity(synced = false))
        runCatching { pushPackageToCloudIfAdmin(finalPkg) }
        finalPkg
    }

    suspend fun generateCustomTopic(
        track: VisualSubjectTrack,
        chapterTitle: String,
        topicTitle: String,
        exactQuestion: String
    ): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val slug = (topicTitle.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(36))
            .ifBlank { UUID.randomUUID().toString().take(8) }
        val pkgId = "vls_${track.shortLabel.lowercase()}_${slug}"
        val uid = auth?.currentUser?.uid.orEmpty()
        val generated = aiGenerator.generateVisualModule(
            packageId = pkgId,
            subjectId = track.subjectId,
            subjectName = track.fullTitle,
            chapterId = "ch_custom_${slug.take(16)}",
            chapterTitle = chapterTitle.trim().ifBlank { track.fullTitle },
            topicId = "top_$slug",
            topicTitle = topicTitle.trim(),
            exactQuestionText = exactQuestion.trim(),
            actorUid = uid
        )
        dao.upsertPackage(generated.toEntity(synced = false))
        runCatching { pushPackageToCloudIfAdmin(generated) }
        generated
    }

    /**
     * Admin action: Upload a verified educational diagram (PNG/JPG/WebP or SVG) and attach it
     * to a specific subject, chapter, and topic package.
     */
    suspend fun uploadAdminVerifiedDiagram(
        packageId: String,
        sourceUri: Uri,
        diagramTitle: String,
        diagramCaption: String,
        labels: List<VisualDiagramLabel>,
        replaceDiagramId: String? = null
    ): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val current = dao.getPackageById(packageId)?.toDomainOrNull()
            ?: throw IllegalStateException("Topic package not found.")

        val mimeType = context.contentResolver.getType(sourceUri).orEmpty().lowercase()
        val displayName = resolveFileName(sourceUri) ?: "diagram_${System.currentTimeMillis()}.png"
        val isSvgFile = mimeType.contains("svg") || displayName.lowercase().endsWith(".svg")

        val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to read selected diagram file.")

        val newDiagId = replaceDiagramId ?: "diag_admin_${UUID.randomUUID().toString().take(8)}"

        val newAsset = if (isSvgFile) {
            val rawSvg = bytes.toString(Charsets.UTF_8)
            val check = SvgDiagramSanitizer.sanitizeAndValidate(rawSvg)
            if (!check.isValid) {
                throw IllegalStateException("Invalid SVG diagram: ${check.issues.joinToString("; ")}")
            }
            VisualDiagramAsset(
                id = newDiagId,
                title = diagramTitle.trim().ifBlank { "Verified Educational Diagram" },
                caption = diagramCaption.trim(),
                diagramType = "ADMIN_VERIFIED_SVG",
                svgContent = check.sanitizedSvg,
                labels = labels,
                source = VisualDiagramSource.ADMIN_UPLOADED,
                isVerified = true,
                flaggedForReview = false,
                reviewNote = "Verified & uploaded by Administrator."
            )
        } else {
            // Save crisp local copy for instant offline viewing
            val localDir = File(context.filesDir, "visual_studio_diagrams/$packageId").apply { mkdirs() }
            val safeFileName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val localFile = File(localDir, "${newDiagId}_$safeFileName")
            localFile.writeBytes(bytes)

            // Upload to Firebase Storage if online
            var storagePath = ""
            var downloadUrl = ""
            runCatching {
                val refPath = "visualLearningStudio/$packageId/diagrams/${localFile.name}"
                val ref = storage?.reference?.child(refPath)
                if (ref != null) {
                    ref.putBytes(bytes).await()
                    downloadUrl = ref.downloadUrl.await().toString()
                    storagePath = refPath
                }
            }.onFailure { err ->
                Log.w(TAG, "Cloud storage upload skipped/deferred (local verified file preserved): ${err.localizedMessage}")
            }

            VisualDiagramAsset(
                id = newDiagId,
                title = diagramTitle.trim().ifBlank { "Verified Educational Diagram" },
                caption = diagramCaption.trim(),
                diagramType = "ADMIN_VERIFIED_IMAGE",
                uploadedImageUrl = downloadUrl,
                localImagePath = localFile.absolutePath,
                storagePath = storagePath,
                labels = labels,
                source = VisualDiagramSource.ADMIN_UPLOADED,
                isVerified = true,
                flaggedForReview = false,
                reviewNote = "Verified & uploaded by Administrator."
            )
        }

        val updatedDiagrams = if (replaceDiagramId != null && current.diagrams.any { it.id == replaceDiagramId }) {
            current.diagrams.map { if (it.id == replaceDiagramId) newAsset else it }
        } else {
            listOf(newAsset) + current.diagrams
        }

        val updated = current.copy(
            diagrams = updatedDiagrams,
            hasUnverifiedDiagrams = updatedDiagrams.any { !it.isVerified || it.flaggedForReview },
            versionNumber = current.versionNumber + 1,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        dao.upsertPackage(updated.toEntity(synced = false))
        runCatching { pushPackageToCloudIfAdmin(updated) }
        updated
    }

    /**
     * Admin action: Edit diagram title, caption, labels, and inline SVG label text; optionally mark verified.
     */
    suspend fun updateDiagramLabels(
        packageId: String,
        diagramId: String,
        newTitle: String,
        newCaption: String,
        newLabels: List<VisualDiagramLabel>,
        markVerified: Boolean
    ): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val current = dao.getPackageById(packageId)?.toDomainOrNull()
            ?: throw IllegalStateException("Topic package not found.")

        val updatedDiagrams = current.diagrams.map { d ->
            if (d.id != diagramId) {
                d
            } else {
                // Build SVG inline text replacement map when label titles changed
                val replacements = mutableMapOf<String, String>()
                d.labels.forEachIndexed { idx, oldLbl ->
                    val updatedLbl = newLabels.getOrNull(idx)
                    if (updatedLbl != null && oldLbl.label.isNotBlank() && updatedLbl.label.isNotBlank()) {
                        replacements[oldLbl.label] = updatedLbl.label
                    }
                }
                val updatedSvg = if (d.svgContent.isNotBlank()) {
                    SvgDiagramSanitizer.replaceTextLabelsInSvg(d.svgContent, replacements)
                } else {
                    d.svgContent
                }
                d.copy(
                    title = newTitle.trim().ifBlank { d.title },
                    caption = newCaption.trim(),
                    svgContent = updatedSvg,
                    labels = newLabels,
                    isVerified = markVerified,
                    flaggedForReview = !markVerified,
                    source = if (markVerified && d.source == VisualDiagramSource.AI_GENERATED_UNVERIFIED) {
                        VisualDiagramSource.CURATED_VERIFIED
                    } else {
                        d.source
                    },
                    reviewNote = if (markVerified) {
                        "Verified by Administrator."
                    } else {
                        "Flagged for Administrator review."
                    }
                )
            }
        }

        val updated = current.copy(
            diagrams = updatedDiagrams,
            hasUnverifiedDiagrams = updatedDiagrams.any { !it.isVerified || it.flaggedForReview },
            versionNumber = current.versionNumber + 1,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        dao.upsertPackage(updated.toEntity(synced = false))
        runCatching { pushPackageToCloudIfAdmin(updated) }
        updated
    }

    suspend fun removeDiagram(packageId: String, diagramId: String): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val current = dao.getPackageById(packageId)?.toDomainOrNull()
            ?: throw IllegalStateException("Topic package not found.")
        val updatedDiagrams = current.diagrams.filterNot { it.id == diagramId }
        val updated = current.copy(
            diagrams = updatedDiagrams,
            hasUnverifiedDiagrams = updatedDiagrams.any { !it.isVerified || it.flaggedForReview },
            versionNumber = current.versionNumber + 1,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        dao.upsertPackage(updated.toEntity(synced = false))
        runCatching { pushPackageToCloudIfAdmin(updated) }
        updated
    }

    suspend fun approveAndPublishPackage(
        packageId: String,
        reviewerNote: String,
        verifyAllDiagrams: Boolean = true
    ): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val current = dao.getPackageById(packageId)?.toDomainOrNull()
            ?: throw IllegalStateException("Topic package not found.")
        val adminUid = auth?.currentUser?.uid.orEmpty()

        val finalDiagrams = if (verifyAllDiagrams) {
            current.diagrams.map { d ->
                val validGraphic = d.uploadedImageUrl.isNotBlank() ||
                    d.localImagePath.isNotBlank() ||
                    SvgDiagramSanitizer.sanitizeAndValidate(d.svgContent).isValid
                if (validGraphic) {
                    d.copy(
                        isVerified = true,
                        flaggedForReview = false,
                        source = if (d.source == VisualDiagramSource.ADMIN_UPLOADED) {
                            VisualDiagramSource.ADMIN_UPLOADED
                        } else {
                            VisualDiagramSource.CURATED_VERIFIED
                        },
                        reviewNote = "Approved & verified by Administrator."
                    )
                } else {
                    d.copy(isVerified = false, flaggedForReview = true)
                }
            }
        } else {
            current.diagrams
        }

        val updated = current.copy(
            diagrams = finalDiagrams,
            workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
            hasUnverifiedDiagrams = finalDiagrams.any { !it.isVerified || it.flaggedForReview },
            adminReviewerNote = reviewerNote.trim().ifBlank { "Approved for 3rd MBBS student publication." },
            approvedByUid = adminUid,
            versionNumber = current.versionNumber + 1,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        dao.upsertPackage(updated.toEntity(synced = false))
        runCatching { pushPackageToCloudIfAdmin(updated) }
        updated
    }

    suspend fun withdrawPackage(packageId: String, reason: String): VisualStudioTopicPackage = withContext(Dispatchers.IO) {
        val current = dao.getPackageById(packageId)?.toDomainOrNull()
            ?: throw IllegalStateException("Topic package not found.")
        val updated = current.copy(
            workflowStatus = VisualWorkflowStatus.WITHDRAWN,
            adminReviewerNote = reason.trim().ifBlank { "Withdrawn for revision by Administrator." },
            versionNumber = current.versionNumber + 1,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        dao.upsertPackage(updated.toEntity(synced = false))
        runCatching { pushPackageToCloudIfAdmin(updated) }
        updated
    }

    suspend fun syncFromCloud(isAdmin: Boolean): Int = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext 0
        var syncedCount = 0
        runCatching {
            val query = if (isAdmin) {
                db.collection(COLLECTION_VISUAL_STUDIO).get().await()
            } else {
                db.collection(COLLECTION_VISUAL_STUDIO)
                    .whereEqualTo("workflowStatus", VisualWorkflowStatus.APPROVED_PUBLISHED.name)
                    .get()
                    .await()
            }
            for (doc in query.documents) {
                val payload = doc.getString("payloadJson") ?: continue
                val remotePkg = runCatching {
                    json.decodeFromString(VisualStudioTopicPackage.serializer(), payload)
                }.getOrNull() ?: continue
                val local = dao.getPackageById(remotePkg.packageId)
                if (local == null || remotePkg.updatedAtEpochMs >= local.updatedAtEpochMs) {
                    dao.upsertPackage(remotePkg.toEntity(synced = true))
                    syncedCount++
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Cloud sync for Visual Learning Studio skipped: ${err.localizedMessage}")
        }
        syncedCount
    }

    // --- Student Active Recall Progress ---

    suspend fun toggleFlashcardMastered(studentUid: String, packageId: String, cardId: String) = withContext(Dispatchers.IO) {
        val uid = studentUid.ifBlank { "local_student" }
        val existing = dao.getProgress(packageId, uid)
        val set = decodeStringList(existing?.masteredFlashcardIdsJson).toMutableSet()
        if (!set.add(cardId)) set.remove(cardId)
        dao.upsertProgress(
            VisualStudioProgressEntity(
                packageId = packageId,
                studentUid = uid,
                masteredFlashcardIdsJson = encodeStringList(set.toList()),
                completedRecallIdsJson = existing?.completedRecallIdsJson ?: "[]",
                isTopicCompleted = existing?.isTopicCompleted ?: false,
                lastStudiedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleRecallQuestionCompleted(studentUid: String, packageId: String, questionId: String) = withContext(Dispatchers.IO) {
        val uid = studentUid.ifBlank { "local_student" }
        val existing = dao.getProgress(packageId, uid)
        val set = decodeStringList(existing?.completedRecallIdsJson).toMutableSet()
        if (!set.add(questionId)) set.remove(questionId)
        dao.upsertProgress(
            VisualStudioProgressEntity(
                packageId = packageId,
                studentUid = uid,
                masteredFlashcardIdsJson = existing?.masteredFlashcardIdsJson ?: "[]",
                completedRecallIdsJson = encodeStringList(set.toList()),
                isTopicCompleted = existing?.isTopicCompleted ?: false,
                lastStudiedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleTopicCompleted(studentUid: String, packageId: String) = withContext(Dispatchers.IO) {
        val uid = studentUid.ifBlank { "local_student" }
        val existing = dao.getProgress(packageId, uid)
        dao.upsertProgress(
            VisualStudioProgressEntity(
                packageId = packageId,
                studentUid = uid,
                masteredFlashcardIdsJson = existing?.masteredFlashcardIdsJson ?: "[]",
                completedRecallIdsJson = existing?.completedRecallIdsJson ?: "[]",
                isTopicCompleted = !(existing?.isTopicCompleted ?: false),
                lastStudiedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun pushPackageToCloudIfAdmin(pkg: VisualStudioTopicPackage) {
        val db = firestore ?: return
        val payloadJson = json.encodeToString(VisualStudioTopicPackage.serializer(), pkg)
        val docMap = mapOf(
            "packageId" to pkg.packageId,
            "subjectId" to pkg.subjectId,
            "subjectName" to pkg.subjectName,
            "chapterTitle" to pkg.chapterTitle,
            "topicTitle" to pkg.topicTitle,
            "workflowStatus" to pkg.workflowStatus.name,
            "hasUnverifiedDiagrams" to pkg.hasUnverifiedDiagrams,
            "versionNumber" to pkg.versionNumber,
            "updatedAtEpochMs" to pkg.updatedAtEpochMs,
            "payloadJson" to payloadJson
        )
        db.collection(COLLECTION_VISUAL_STUDIO)
            .document(pkg.packageId)
            .set(docMap)
            .await()
        dao.upsertPackage(pkg.toEntity(synced = true))
    }

    private fun VisualStudioTopicPackage.toEntity(synced: Boolean) = VisualStudioPackageEntity(
        packageId = packageId,
        subjectId = subjectId,
        subjectName = subjectName,
        chapterId = chapterId,
        chapterTitle = chapterTitle,
        topicId = topicId,
        topicTitle = topicTitle,
        linkedQuestionId = linkedQuestionId,
        linkedQuestionText = linkedQuestionText,
        payloadJson = json.encodeToString(VisualStudioTopicPackage.serializer(), this),
        workflowStatus = workflowStatus.name,
        hasUnverifiedDiagrams = hasUnverifiedDiagrams,
        isCuratedSeed = isCuratedSeed,
        versionNumber = versionNumber,
        updatedAtEpochMs = updatedAtEpochMs,
        synced = synced
    )

    private fun VisualStudioPackageEntity.toDomainOrNull(): VisualStudioTopicPackage? =
        runCatching { json.decodeFromString(VisualStudioTopicPackage.serializer(), payloadJson) }.getOrNull()

    private fun decodeStringList(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString(ListSerializer(String.serializer()), raw) }.getOrDefault(emptyList())

    private fun encodeStringList(list: List<String>): String =
        json.encodeToString(ListSerializer(String.serializer()), list)

    private fun resolveFileName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    companion object {
        private const val TAG = "VisualStudioRepo"
        const val COLLECTION_VISUAL_STUDIO = "visual_learning_studio"

        fun buildPackageId(subjectId: String, chapterId: String, itemId: String): String {
            val cleanSubj = subjectId.replace(Regex("[^a-zA-Z0-9_]"), "_").take(20)
            val cleanItem = itemId.replace(Regex("[^a-zA-Z0-9_]"), "_").take(48)
            return "vls_${cleanSubj}_${cleanItem}"
        }
    }
}
