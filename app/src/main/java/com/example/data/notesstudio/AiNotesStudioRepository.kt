package com.example.data.notesstudio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.local.AiNotesStudioDao
import com.example.data.local.StudentTopicMaterialProgressEntity
import com.example.data.local.StudioFlashcardEntity
import com.example.data.local.StudyMaterialPackageEntity
import com.example.data.local.StudyMaterialVersionEntity
import com.example.domain.model.AiFlashcardCategory
import com.example.domain.model.ExamOrientedNotesBundle
import com.example.domain.model.FlashcardRecallAction
import com.example.domain.model.NotePageAsset
import com.example.domain.model.NotesStudioWorkflowStatus
import com.example.domain.model.NotesUploadSourceType
import com.example.domain.model.OcrExtractionPayload
import com.example.domain.model.StudentTopicMaterialProgress
import com.example.domain.model.StudioFlashcard
import com.example.domain.model.StudyMaterialPackage
import com.example.domain.model.StudyMaterialVersionRecord
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "AiNotesStudioRepo"

data class UploadFileInput(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

class AiNotesStudioRepository(
    private val context: Context,
    private val dao: AiNotesStudioDao,
    private val aiBackend: AiNotesStudioBackend,
    private val enableCloudSync: Boolean = true
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val firestore: FirebaseFirestore? by lazy {
        if (!enableCloudSync) return@lazy null
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseFirestore.getInstance() else null
        }.getOrNull()
    }

    private val storage: FirebaseStorage? by lazy {
        if (!enableCloudSync) return@lazy null
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseStorage.getInstance() else null
        }.getOrNull()
    }

    private fun notesStorageDir(packageId: String): File {
        val dir = File(context.filesDir, "ai_notes_studio/$packageId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    // --- Admin Observers ---
    fun observeAllPackagesForAdmin(): Flow<List<StudyMaterialPackage>> =
        combine(
            dao.observeAllPackages(),
            dao.observePublishedFlashcards()
        ) { packages, _ ->
            packages.map { entity ->
                val cardCount = dao.getFlashcardsForPackageSync(entity.packageId).size
                entity.toDomain(cardCount)
            }
        }

    fun observePackageById(packageId: String): Flow<StudyMaterialPackage?> =
        combine(
            dao.observePackageById(packageId),
            dao.observeFlashcardsForPackage(packageId)
        ) { entity, cards ->
            entity?.toDomain(cards.size)
        }

    fun observeVersionsForPackage(packageId: String): Flow<List<StudyMaterialVersionRecord>> =
        dao.observeVersionsForPackage(packageId).map { list -> list.map { it.toDomain() } }

    fun observeAllFlashcardsForPackageAdmin(packageId: String): Flow<List<StudioFlashcard>> =
        dao.observeFlashcardsForPackage(packageId).map { list -> list.map { it.toDomain() } }

    // --- Student Strictly-Published Observers ---
    fun observePublishedPackagesForStudent(): Flow<List<StudyMaterialPackage>> =
        combine(
            dao.observePublishedPackages(),
            dao.observePublishedFlashcards()
        ) { packages, allPublishedCards ->
            val countsByPkg = allPublishedCards.groupingBy { it.packageId }.eachCount()
            packages
                .filter { it.workflowStatus == NotesStudioWorkflowStatus.APPROVED_PUBLISHED.name }
                .map { it.toDomain(countsByPkg[it.packageId] ?: 0) }
        }

    fun observePublishedPackagesForScheduleTopic(scheduleTopicId: String): Flow<List<StudyMaterialPackage>> =
        combine(
            dao.observePublishedPackagesForScheduleTopic(scheduleTopicId),
            dao.observePublishedFlashcards()
        ) { packages, allPublishedCards ->
            val countsByPkg = allPublishedCards.groupingBy { it.packageId }.eachCount()
            packages
                .filter { it.workflowStatus == NotesStudioWorkflowStatus.APPROVED_PUBLISHED.name }
                .map { it.toDomain(countsByPkg[it.packageId] ?: 0) }
        }

    fun observePublishedFlashcardsForPackage(packageId: String): Flow<List<StudioFlashcard>> =
        dao.observePublishedFlashcardsForPackage(packageId).map { list ->
            list.filter { it.isPublished }.map { it.toDomain() }
        }

    fun observeStudentProgress(studentUid: String): Flow<List<StudentTopicMaterialProgress>> =
        dao.observeProgressForStudent(studentUid).map { list -> list.map { it.toDomain() } }

    suspend fun getPublishedPackageForStudentSync(packageId: String): Result<StudyMaterialPackage> {
        val entity = dao.getPackageByIdSync(packageId)
            ?: return Result.failure(IllegalArgumentException("Study material not found."))
        if (entity.workflowStatus != NotesStudioWorkflowStatus.APPROVED_PUBLISHED.name) {
            return Result.failure(
                SecurityException("Access denied: Only Administrator-approved & published study materials are accessible to students.")
            )
        }
        val cards = dao.getFlashcardsForPackageSync(packageId).count { it.isPublished }
        return Result.success(entity.toDomain(cards))
    }

    suspend fun getPublishedPackagesForStudentSync(): List<StudyMaterialPackage> {
        val pkgs = dao.getPublishedPackagesSync()
        val cards = dao.getPublishedFlashcardsSync().groupingBy { it.packageId }.eachCount()
        return pkgs.map { it.toDomain(cards[it.packageId] ?: 0) }
    }

    // --- 1. Admin Notes Upload (Multi-page Images, PDFs, Handwritten/Printed Notes) ---
    suspend fun createUploadPackageFromUris(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        mbbsYearId: String,
        mbbsYearLabel: String,
        subjectId: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        linkedScheduleTopicId: String?,
        linkedSyllabusTopicId: String?,
        sourceType: NotesUploadSourceType,
        configuredMarkPatterns: List<Int>,
        uris: List<Uri>
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Administrator role required to upload notes."))
        if (uris.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Select at least one image, PDF, or note file."))
        if (uris.size > MAX_PAGES_PER_UPLOAD) {
            return@withContext Result.failure(IllegalArgumentException("Maximum $MAX_PAGES_PER_UPLOAD files per upload batch to stay within free-tier processing limits."))
        }
        runCatching {
            val inputs = uris.mapIndexed { idx, uri ->
                val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "image/jpeg" }
                val fileName = resolveFileName(uri) ?: "note_page_${idx + 1}"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not read selected file: $fileName")
                UploadFileInput(fileName = fileName, mimeType = mime, bytes = bytes)
            }
            createUploadPackageFromFiles(
                isAdmin = true,
                adminUid = adminUid,
                adminName = adminName,
                mbbsYearId = mbbsYearId,
                mbbsYearLabel = mbbsYearLabel,
                subjectId = subjectId,
                subjectName = subjectName,
                unitTitle = unitTitle,
                chapterTitle = chapterTitle,
                topicTitle = topicTitle,
                subtopicTitle = subtopicTitle,
                linkedScheduleTopicId = linkedScheduleTopicId,
                linkedSyllabusTopicId = linkedSyllabusTopicId,
                sourceType = sourceType,
                configuredMarkPatterns = configuredMarkPatterns,
                files = inputs
            ).getOrThrow()
        }
    }

    suspend fun createUploadPackageFromFiles(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        mbbsYearId: String,
        mbbsYearLabel: String,
        subjectId: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        linkedScheduleTopicId: String?,
        linkedSyllabusTopicId: String?,
        sourceType: NotesUploadSourceType,
        configuredMarkPatterns: List<Int>,
        files: List<UploadFileInput>
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Administrator role required to upload notes."))
        if (topicTitle.isBlank() || subjectName.isBlank() || chapterTitle.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Subject, chapter, and topic are required."))
        }
        if (files.isEmpty()) return@withContext Result.failure(IllegalArgumentException("At least one page or document is required."))
        if (files.size > MAX_PAGES_PER_UPLOAD) {
            return@withContext Result.failure(IllegalArgumentException("Maximum $MAX_PAGES_PER_UPLOAD files allowed per batch."))
        }

        runCatching {
            val now = System.currentTimeMillis()
            val packageId = "pkg_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val marks = configuredMarkPatterns.filter { it in listOf(2, 5, 10, 15) }.distinct().sorted()
                .ifEmpty { listOf(2, 5, 10, 15) }

            val savedPages = mutableListOf<NotePageAsset>()
            var storageNotice = "Original files stored securely in app-private storage with SHA-256 integrity checksums."

            files.forEachIndexed { idx, input ->
                if (input.bytes.isEmpty()) {
                    throw IllegalArgumentException("File '${input.fileName}' is empty.")
                }
                if (input.bytes.size > MAX_FILE_SIZE_BYTES) {
                    throw IllegalArgumentException("File '${input.fileName}' exceeds the 15 MB per-file safety limit.")
                }
                val (asset, notice) = persistPageAsset(packageId, idx + 1, input, now)
                savedPages += asset
                if (notice.isNotBlank()) storageNotice = notice
            }

            val entity = StudyMaterialPackageEntity(
                packageId = packageId,
                mbbsYearId = mbbsYearId.ifBlank { "year_3" },
                mbbsYearLabel = mbbsYearLabel.ifBlank { "Third MBBS" },
                subjectId = subjectId.ifBlank { "subj_general" },
                subjectName = subjectName.trim(),
                unitTitle = unitTitle.trim(),
                chapterTitle = chapterTitle.trim(),
                topicTitle = topicTitle.trim(),
                subtopicTitle = subtopicTitle.trim(),
                linkedScheduleTopicId = linkedScheduleTopicId?.takeIf { it.isNotBlank() },
                linkedSyllabusTopicId = linkedSyllabusTopicId?.takeIf { it.isNotBlank() },
                sourceType = sourceType.name,
                workflowStatus = NotesStudioWorkflowStatus.UPLOADED.name,
                versionNumber = 1,
                pagesJson = json.encodeToString(savedPages),
                ocrExtractionJson = null,
                examNotesJson = null,
                configuredMarkPatternsJson = json.encodeToString(marks),
                storageNotice = storageNotice,
                createdByAdminUid = adminUid,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(entity)
            recordVersion(
                packageId = packageId,
                versionNumber = 1,
                action = "UPLOADED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Uploaded ${savedPages.size} page(s) (${sourceType.label}) for $subjectName • $topicTitle",
                snapshotJson = entity.pagesJson,
                timestampMs = now
            )
            pushPackageToCloudSafe(entity)
            entity.toDomain(0)
        }
    }

    suspend fun reorderPages(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        fromIndex: Int,
        toIndex: Int
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val pages = decodePages(entity.pagesJson).sortedBy { it.pageOrder }.toMutableList()
            if (fromIndex !in pages.indices || toIndex !in pages.indices) {
                throw IllegalArgumentException("Invalid page order index.")
            }
            val moved = pages.removeAt(fromIndex)
            pages.add(toIndex, moved)
            val reindexed = pages.mapIndexed { idx, p -> p.copy(pageOrder = idx + 1) }
            val now = System.currentTimeMillis()
            val nextVersion = entity.versionNumber + 1
            val updated = entity.copy(
                pagesJson = json.encodeToString(reindexed),
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(updated)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "PAGES_REORDERED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Moved page ${fromIndex + 1} to position ${toIndex + 1}",
                snapshotJson = updated.pagesJson,
                timestampMs = now
            )
            pushPackageToCloudSafe(updated)
            updated.toDomain(dao.getFlashcardsForPackageSync(packageId).size)
        }
    }

    suspend fun replacePage(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        pageId: String,
        replacement: UploadFileInput
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required."))
        if (replacement.bytes.isEmpty() || replacement.bytes.size > MAX_FILE_SIZE_BYTES) {
            return@withContext Result.failure(IllegalArgumentException("Replacement file must be non-empty and <= 15 MB."))
        }
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val pages = decodePages(entity.pagesJson).sortedBy { it.pageOrder }.toMutableList()
            val targetIdx = pages.indexOfFirst { it.pageId == pageId }
            if (targetIdx < 0) throw IllegalArgumentException("Target page not found.")

            val now = System.currentTimeMillis()
            val (newAsset, notice) = persistPageAsset(packageId, pages[targetIdx].pageOrder, replacement, now)
            val oldName = pages[targetIdx].fileName
            pages[targetIdx] = newAsset
            val nextVersion = entity.versionNumber + 1
            val updated = entity.copy(
                pagesJson = json.encodeToString(pages),
                storageNotice = notice.ifBlank { entity.storageNotice },
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(updated)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "PAGE_REPLACED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Replaced page ${newAsset.pageOrder} ($oldName -> ${replacement.fileName})",
                snapshotJson = updated.pagesJson,
                timestampMs = now
            )
            pushPackageToCloudSafe(updated)
            updated.toDomain(dao.getFlashcardsForPackageSync(packageId).size)
        }
    }

    suspend fun updatePackageMetadata(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        mbbsYearId: String,
        mbbsYearLabel: String,
        subjectId: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        linkedScheduleTopicId: String?,
        configuredMarkPatterns: List<Int>
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val now = System.currentTimeMillis()
            val nextVersion = entity.versionNumber + 1
            val marks = configuredMarkPatterns.filter { it in listOf(2, 5, 10, 15) }.distinct().sorted()
                .ifEmpty { listOf(2, 5, 10, 15) }
            val updated = entity.copy(
                mbbsYearId = mbbsYearId,
                mbbsYearLabel = mbbsYearLabel,
                subjectId = subjectId,
                subjectName = subjectName.trim(),
                unitTitle = unitTitle.trim(),
                chapterTitle = chapterTitle.trim(),
                topicTitle = topicTitle.trim(),
                subtopicTitle = subtopicTitle.trim(),
                linkedScheduleTopicId = linkedScheduleTopicId?.takeIf { it.isNotBlank() },
                configuredMarkPatternsJson = json.encodeToString(marks),
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(updated)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "METADATA_UPDATED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Updated organization/mark patterns (${marks.joinToString(",")}M) for $subjectName • $topicTitle",
                snapshotJson = "",
                timestampMs = now
            )
            pushPackageToCloudSafe(updated)
            updated.toDomain(dao.getFlashcardsForPackageSync(packageId).size)
        }
    }

    suspend fun deletePackage(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val now = System.currentTimeMillis()
            recordVersion(
                packageId = packageId,
                versionNumber = entity.versionNumber + 1,
                action = "DELETED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Deleted material '${entity.topicTitle}': ${reason.ifBlank { "Admin cleanup" }}",
                snapshotJson = "",
                timestampMs = now
            )
            dao.deleteFlashcardsForPackage(packageId)
            dao.deletePackageById(packageId)
            notesStorageDir(packageId).deleteRecursively()
            runCatching {
                firestore?.collection("ai_study_materials")?.document(packageId)?.delete()?.await()
            }
            Unit
        }
    }

    // --- 2. AI Content Extraction (OCR/Vision) & Admin Verification ---
    suspend fun runOcrExtraction(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required to run OCR extraction."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val pages = decodePages(entity.pagesJson).sortedBy { it.pageOrder }
            val ocrPayload = aiBackend.extractOcr(
                pages = pages,
                mbbsYearLabel = entity.mbbsYearLabel,
                subjectName = entity.subjectName,
                unitTitle = entity.unitTitle,
                chapterTitle = entity.chapterTitle,
                topicTitle = entity.topicTitle,
                subtopicTitle = entity.subtopicTitle
            ).getOrThrow()

            val now = System.currentTimeMillis()
            val nextVersion = entity.versionNumber + 1
            val updated = entity.copy(
                ocrExtractionJson = json.encodeToString(ocrPayload),
                workflowStatus = NotesStudioWorkflowStatus.OCR_EXTRACTED.name,
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(updated)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "OCR_EXTRACTED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Extracted OCR across ${pages.size} page(s); ${ocrPayload.unclearSections.size} unclear section(s) flagged.",
                snapshotJson = "",
                timestampMs = now
            )
            pushPackageToCloudSafe(updated)
            updated.toDomain(dao.getFlashcardsForPackageSync(packageId).size)
        }
    }

    suspend fun saveAndVerifyOcr(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        editedFullText: String,
        adminVerificationNote: String
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required to verify OCR."))
        if (editedFullText.isBlank()) return@withContext Result.failure(IllegalArgumentException("Verified OCR text cannot be empty."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val now = System.currentTimeMillis()
            val existingOcr = decodeOcr(entity.ocrExtractionJson) ?: OcrExtractionPayload()
            val verifiedOcr = existingOcr.copy(
                extractedFullText = editedFullText.trim(),
                isVerifiedByAdmin = true,
                verifiedByAdminUid = adminUid,
                verifiedAtEpochMs = now,
                adminVerificationNote = adminVerificationNote.trim()
            )
            val nextVersion = entity.versionNumber + 1
            val updated = entity.copy(
                ocrExtractionJson = json.encodeToString(verifiedOcr),
                workflowStatus = if (entity.workflowStatus == NotesStudioWorkflowStatus.UPLOADED.name) {
                    NotesStudioWorkflowStatus.OCR_EXTRACTED.name
                } else {
                    entity.workflowStatus
                },
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(updated)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "OCR_VERIFIED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Admin verified extracted OCR text. ${adminVerificationNote.take(80)}",
                snapshotJson = "",
                timestampMs = now
            )
            pushPackageToCloudSafe(updated)
            updated.toDomain(dao.getFlashcardsForPackageSync(packageId).size)
        }
    }

    // --- 3 & 4. Generate AI Exam-Oriented Notes + Instant Flashcards (Always Draft Until Admin Approves!) ---
    suspend fun generateNotesAndFlashcards(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        markPatternsOverride: List<Int>? = null
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required to generate study materials."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val ocr = decodeOcr(entity.ocrExtractionJson)
                ?: throw IllegalStateException("Run OCR extraction and verify the extracted content first.")
            if (!ocr.isVerifiedByAdmin) {
                throw IllegalStateException("Verify extracted OCR content before generating exam-oriented notes and flashcards.")
            }
            val marks = (markPatternsOverride ?: decodeMarkPatterns(entity.configuredMarkPatternsJson))
                .filter { it in listOf(2, 5, 10, 15) }
                .distinct()
                .sorted()
                .ifEmpty { listOf(2, 5, 10, 15) }
            val pages = decodePages(entity.pagesJson)

            val examNotes = aiBackend.generateExamNotes(
                verifiedOcr = ocr,
                mbbsYearLabel = entity.mbbsYearLabel,
                subjectName = entity.subjectName,
                unitTitle = entity.unitTitle,
                chapterTitle = entity.chapterTitle,
                topicTitle = entity.topicTitle,
                subtopicTitle = entity.subtopicTitle,
                markPatterns = marks,
                totalPages = pages.size.coerceAtLeast(1)
            ).getOrThrow()

            val cardDrafts = aiBackend.generateFlashcards(
                verifiedOcr = ocr,
                examNotes = examNotes,
                subjectName = entity.subjectName,
                chapterTitle = entity.chapterTitle,
                topicTitle = entity.topicTitle
            ).getOrThrow()

            val now = System.currentTimeMillis()
            // Replace draft flashcards; strictly keep isPublished = false until Admin approves!
            dao.deleteFlashcardsForPackage(packageId)
            val cardEntities = cardDrafts.mapIndexed { idx, draft ->
                StudioFlashcardEntity(
                    cardId = "${packageId}_fc_${idx + 1}_${UUID.randomUUID().toString().take(6)}",
                    packageId = packageId,
                    linkedScheduleTopicId = entity.linkedScheduleTopicId,
                    subjectId = entity.subjectId,
                    subjectName = entity.subjectName,
                    chapterTitle = entity.chapterTitle,
                    topicTitle = entity.topicTitle,
                    category = AiFlashcardCategory.fromRaw(draft.category).name,
                    frontQuestion = draft.frontQuestion.trim(),
                    backAnswer = draft.backAnswer.trim(),
                    sourcePageRef = draft.sourcePageRef,
                    uploadedSourceBasis = draft.uploadedSourceBasis.trim(),
                    isAiSupplementary = draft.isAiSupplementary,
                    isPublished = false,
                    isDifficult = false,
                    repetitions = 0,
                    intervalDays = 0,
                    easeFactor = 2.5f,
                    lapseCount = 0,
                    nextReviewAtEpochMs = now,
                    lastReviewedAtEpochMs = null,
                    createdAtEpochMs = now + idx,
                    synced = false
                )
            }
            dao.upsertFlashcards(cardEntities)

            val nextVersion = entity.versionNumber + 1
            val updated = entity.copy(
                examNotesJson = json.encodeToString(examNotes),
                configuredMarkPatternsJson = json.encodeToString(marks),
                workflowStatus = NotesStudioWorkflowStatus.AI_DRAFT_READY.name,
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(updated)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "AI_GENERATED_DRAFT",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Generated ${examNotes.sections.size} MBBS sections, ${examNotes.markWiseAnswers.size} mark-wise answers (${marks.joinToString(",")}M), and ${cardEntities.size} draft flashcards (unpublished).",
                snapshotJson = "",
                timestampMs = now
            )
            pushPackageToCloudSafe(updated)
            pushFlashcardsToCloudSafe(cardEntities)
            updated.toDomain(cardEntities.size)
        }
    }

    suspend fun updateExamNotesDraft(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        updatedNotes: ExamOrientedNotesBundle,
        editNote: String
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required to edit notes."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val now = System.currentTimeMillis()
            val nextVersion = entity.versionNumber + 1
            val updated = entity.copy(
                examNotesJson = json.encodeToString(updatedNotes),
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(updated)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "NOTES_EDITED",
                actorUid = adminUid,
                actorName = adminName,
                summary = editNote.ifBlank { "Admin manually edited structured MBBS exam notes." },
                snapshotJson = "",
                timestampMs = now
            )
            pushPackageToCloudSafe(updated)
            updated.toDomain(dao.getFlashcardsForPackageSync(packageId).size)
        }
    }

    suspend fun updateAdminFlashcard(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        cardId: String?,
        category: AiFlashcardCategory,
        frontQuestion: String,
        backAnswer: String,
        sourcePageRef: Int?,
        uploadedSourceBasis: String,
        isAiSupplementary: Boolean
    ): Result<StudioFlashcard> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Admin access required."))
        if (frontQuestion.isBlank() || backAnswer.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Flashcard question and answer cannot be blank."))
        }
        runCatching {
            val pkg = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val now = System.currentTimeMillis()
            val existing = cardId?.let { dao.getFlashcardByIdSync(it) }
            val isPublished = pkg.workflowStatus == NotesStudioWorkflowStatus.APPROVED_PUBLISHED.name
            val entity = if (existing != null) {
                existing.copy(
                    category = category.name,
                    frontQuestion = frontQuestion.trim(),
                    backAnswer = backAnswer.trim(),
                    sourcePageRef = sourcePageRef,
                    uploadedSourceBasis = uploadedSourceBasis.trim(),
                    isAiSupplementary = isAiSupplementary,
                    isPublished = isPublished,
                    synced = false
                )
            } else {
                StudioFlashcardEntity(
                    cardId = "${packageId}_fc_${UUID.randomUUID().toString().take(8)}",
                    packageId = packageId,
                    linkedScheduleTopicId = pkg.linkedScheduleTopicId,
                    subjectId = pkg.subjectId,
                    subjectName = pkg.subjectName,
                    chapterTitle = pkg.chapterTitle,
                    topicTitle = pkg.topicTitle,
                    category = category.name,
                    frontQuestion = frontQuestion.trim(),
                    backAnswer = backAnswer.trim(),
                    sourcePageRef = sourcePageRef,
                    uploadedSourceBasis = uploadedSourceBasis.trim(),
                    isAiSupplementary = isAiSupplementary,
                    isPublished = isPublished,
                    nextReviewAtEpochMs = now,
                    createdAtEpochMs = now,
                    synced = false
                )
            }
            dao.upsertFlashcard(entity)
            recordVersion(
                packageId = packageId,
                versionNumber = pkg.versionNumber + 1,
                action = if (existing != null) "FLASHCARD_EDITED" else "FLASHCARD_ADDED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "${if (existing != null) "Edited" else "Added"} ${category.label} flashcard.",
                snapshotJson = "",
                timestampMs = now
            )
            pushFlashcardsToCloudSafe(listOf(entity))
            entity.toDomain()
        }
    }

    // --- 6. Admin Approval, Publication & Withdrawal ---
    suspend fun approveAndPublishPackage(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        approvalNote: String = ""
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Only verified Administrators can approve and publish materials."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val ocr = decodeOcr(entity.ocrExtractionJson)
                ?: throw IllegalStateException("OCR extraction must be completed and verified before approval.")
            if (!ocr.isVerifiedByAdmin) {
                throw IllegalStateException("Admin must verify OCR content before publishing.")
            }
            val notes = decodeExamNotes(entity.examNotesJson)
                ?: throw IllegalStateException("Generate and review exam-oriented notes before publishing.")
            if (notes.sections.isEmpty() && notes.markWiseAnswers.isEmpty()) {
                throw IllegalStateException("Exam notes must contain structured sections or mark-wise answers before publishing.")
            }

            val now = System.currentTimeMillis()
            val nextVersion = entity.versionNumber + 1
            val published = entity.copy(
                workflowStatus = NotesStudioWorkflowStatus.APPROVED_PUBLISHED.name,
                approvedByAdminUid = adminUid,
                approvedAtEpochMs = now,
                publishedAtEpochMs = now,
                withdrawnAtEpochMs = null,
                withdrawnReason = "",
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(published)
            dao.setFlashcardsPublishedForPackage(packageId, published = true)
            val cards = dao.getFlashcardsForPackageSync(packageId)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "APPROVED_AND_PUBLISHED",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Approved & published to students (${cards.size} flashcards). ${approvalNote.trim()}".trim(),
                snapshotJson = "",
                timestampMs = now
            )
            pushPackageToCloudSafe(published)
            pushFlashcardsToCloudSafe(cards)
            published.toDomain(cards.size)
        }
    }

    suspend fun withdrawPublishedPackage(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        packageId: String,
        reason: String
    ): Result<StudyMaterialPackage> = withContext(Dispatchers.IO) {
        if (!isAdmin) return@withContext Result.failure(SecurityException("Only verified Administrators can withdraw materials."))
        if (reason.isBlank()) return@withContext Result.failure(IllegalArgumentException("Provide an audit reason for withdrawing material."))
        runCatching {
            val entity = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Package not found.")
            val now = System.currentTimeMillis()
            val nextVersion = entity.versionNumber + 1
            val withdrawn = entity.copy(
                workflowStatus = NotesStudioWorkflowStatus.WITHDRAWN.name,
                withdrawnAtEpochMs = now,
                withdrawnReason = reason.trim(),
                versionNumber = nextVersion,
                updatedAtEpochMs = now,
                synced = false
            )
            dao.upsertPackage(withdrawn)
            dao.setFlashcardsPublishedForPackage(packageId, published = false)
            val cards = dao.getFlashcardsForPackageSync(packageId)
            recordVersion(
                packageId = packageId,
                versionNumber = nextVersion,
                action = "WITHDRAWN",
                actorUid = adminUid,
                actorName = adminName,
                summary = "Withdrawn from student access: ${reason.trim()}",
                snapshotJson = "",
                timestampMs = now
            )
            pushPackageToCloudSafe(withdrawn)
            pushFlashcardsToCloudSafe(cards)
            withdrawn.toDomain(cards.size)
        }
    }

    // --- 4 & 5. Spaced Repetition Engine & Student Revision Tracking ---
    suspend fun recordFlashcardRecall(
        studentUid: String,
        cardId: String,
        action: FlashcardRecallAction,
        nowMs: Long = System.currentTimeMillis()
    ): Result<StudioFlashcard> = withContext(Dispatchers.IO) {
        runCatching {
            val card = dao.getFlashcardByIdSync(cardId)
                ?: throw IllegalArgumentException("Flashcard not found.")
            if (!card.isPublished) {
                throw SecurityException("Cannot study unpublished flashcard.")
            }

            val updated = when (action) {
                FlashcardRecallAction.DONT_KNOW -> {
                    // Difficult card: resets streak, lowers ease factor, resurfaces quickly (2 minutes)
                    card.copy(
                        repetitions = 0,
                        intervalDays = 0,
                        easeFactor = max(1.3f, card.easeFactor - 0.2f),
                        isDifficult = true,
                        lapseCount = card.lapseCount + 1,
                        lastReviewedAtEpochMs = nowMs,
                        nextReviewAtEpochMs = nowMs + 2 * 60_000L,
                        synced = false
                    )
                }
                FlashcardRecallAction.HARD -> {
                    card.copy(
                        repetitions = max(1, card.repetitions),
                        intervalDays = 1,
                        easeFactor = max(1.3f, card.easeFactor - 0.15f),
                        isDifficult = true,
                        lastReviewedAtEpochMs = nowMs,
                        nextReviewAtEpochMs = nowMs + 6 * 3_600_000L,
                        synced = false
                    )
                }
                FlashcardRecallAction.KNOW -> {
                    val newReps = card.repetitions + 1
                    val newInterval = when (newReps) {
                        1 -> 1
                        2 -> 3
                        else -> max(4, (card.intervalDays * card.easeFactor).roundToInt())
                    }
                    val newEase = (card.easeFactor + 0.1f).coerceAtMost(3.0f)
                    card.copy(
                        repetitions = newReps,
                        intervalDays = newInterval,
                        easeFactor = newEase,
                        isDifficult = if (newReps >= 2) false else card.isDifficult,
                        lastReviewedAtEpochMs = nowMs,
                        nextReviewAtEpochMs = nowMs + newInterval * 86_400_000L,
                        synced = false
                    )
                }
            }
            dao.upsertFlashcard(updated)

            // Increment student's revision tracking for this package
            val existingProg = dao.getProgressSync(studentUid, card.packageId)
            val newProg = StudentTopicMaterialProgressEntity(
                progressId = existingProg?.progressId ?: "${studentUid}_${card.packageId}",
                studentUid = studentUid,
                packageId = card.packageId,
                scheduleTopicId = card.linkedScheduleTopicId,
                notesRevised = existingProg?.notesRevised ?: false,
                originalNotesViewed = existingProg?.originalNotesViewed ?: false,
                markWisePracticedCount = existingProg?.markWisePracticedCount ?: 0,
                recallQuestionsAnswered = existingProg?.recallQuestionsAnswered ?: 0,
                flashcardsReviewedCount = (existingProg?.flashcardsReviewedCount ?: 0) + 1,
                revisionCount = existingProg?.revisionCount ?: 0,
                lastStudiedAtEpochMs = nowMs,
                synced = false
            )
            dao.upsertProgress(newProg)
            pushProgressToCloudSafe(newProg)
            updated.toDomain()
        }
    }

    suspend fun recordStudentStudyAction(
        studentUid: String,
        packageId: String,
        markNotesRevised: Boolean = false,
        markOriginalViewed: Boolean = false,
        incrementMarkWisePracticed: Boolean = false,
        incrementRecallAnswered: Boolean = false
    ): Result<StudentTopicMaterialProgress> = withContext(Dispatchers.IO) {
        runCatching {
            val pkg = dao.getPackageByIdSync(packageId) ?: throw IllegalArgumentException("Study material not found.")
            if (pkg.workflowStatus != NotesStudioWorkflowStatus.APPROVED_PUBLISHED.name) {
                throw SecurityException("Only published materials can be tracked by students.")
            }
            val now = System.currentTimeMillis()
            val prev = dao.getProgressSync(studentUid, packageId)
            val updated = StudentTopicMaterialProgressEntity(
                progressId = prev?.progressId ?: "${studentUid}_${packageId}",
                studentUid = studentUid,
                packageId = packageId,
                scheduleTopicId = pkg.linkedScheduleTopicId,
                notesRevised = (prev?.notesRevised ?: false) || markNotesRevised,
                originalNotesViewed = (prev?.originalNotesViewed ?: false) || markOriginalViewed,
                markWisePracticedCount = (prev?.markWisePracticedCount ?: 0) + if (incrementMarkWisePracticed) 1 else 0,
                recallQuestionsAnswered = (prev?.recallQuestionsAnswered ?: 0) + if (incrementRecallAnswered) 1 else 0,
                flashcardsReviewedCount = prev?.flashcardsReviewedCount ?: 0,
                revisionCount = (prev?.revisionCount ?: 0) + if (markNotesRevised) 1 else 0,
                lastStudiedAtEpochMs = now,
                synced = false
            )
            dao.upsertProgress(updated)
            pushProgressToCloudSafe(updated)
            updated.toDomain()
        }
    }

    // --- Cloud Sync (Pull published or admin materials safely) ---
    suspend fun syncFromCloudSafe(isAdmin: Boolean) = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext
        runCatching {
            val query = if (isAdmin) {
                db.collection("ai_study_materials").get().await()
            } else {
                db.collection("ai_study_materials")
                    .whereEqualTo("workflowStatus", NotesStudioWorkflowStatus.APPROVED_PUBLISHED.name)
                    .get().await()
            }
            val entities = query.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                StudyMaterialPackageEntity(
                    packageId = data["packageId"] as? String ?: doc.id,
                    mbbsYearId = data["mbbsYearId"] as? String ?: "year_3",
                    mbbsYearLabel = data["mbbsYearLabel"] as? String ?: "Third MBBS",
                    subjectId = data["subjectId"] as? String ?: "subj_general",
                    subjectName = data["subjectName"] as? String ?: "",
                    unitTitle = data["unitTitle"] as? String ?: "",
                    chapterTitle = data["chapterTitle"] as? String ?: "",
                    topicTitle = data["topicTitle"] as? String ?: "",
                    subtopicTitle = data["subtopicTitle"] as? String ?: "",
                    linkedScheduleTopicId = data["linkedScheduleTopicId"] as? String,
                    linkedSyllabusTopicId = data["linkedSyllabusTopicId"] as? String,
                    sourceType = data["sourceType"] as? String ?: NotesUploadSourceType.HANDWRITTEN_NOTES.name,
                    workflowStatus = data["workflowStatus"] as? String ?: NotesStudioWorkflowStatus.UPLOADED.name,
                    versionNumber = (data["versionNumber"] as? Number)?.toInt() ?: 1,
                    pagesJson = data["pagesJson"] as? String ?: "[]",
                    ocrExtractionJson = data["ocrExtractionJson"] as? String,
                    examNotesJson = data["examNotesJson"] as? String,
                    configuredMarkPatternsJson = data["configuredMarkPatternsJson"] as? String ?: "[2,5,10,15]",
                    storageNotice = data["storageNotice"] as? String ?: "",
                    createdByAdminUid = data["createdByAdminUid"] as? String ?: "",
                    createdAtEpochMs = (data["createdAtEpochMs"] as? Number)?.toLong() ?: 0L,
                    updatedAtEpochMs = (data["updatedAtEpochMs"] as? Number)?.toLong() ?: 0L,
                    approvedByAdminUid = data["approvedByAdminUid"] as? String,
                    approvedAtEpochMs = (data["approvedAtEpochMs"] as? Number)?.toLong(),
                    publishedAtEpochMs = (data["publishedAtEpochMs"] as? Number)?.toLong(),
                    withdrawnAtEpochMs = (data["withdrawnAtEpochMs"] as? Number)?.toLong(),
                    withdrawnReason = data["withdrawnReason"] as? String ?: "",
                    synced = true
                )
            }
            if (entities.isNotEmpty()) dao.upsertPackages(entities)

            val fcQuery = if (isAdmin) {
                db.collection("ai_study_flashcards").get().await()
            } else {
                db.collection("ai_study_flashcards").whereEqualTo("isPublished", true).get().await()
            }
            val cards = fcQuery.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val cardId = data["cardId"] as? String ?: doc.id
                val local = dao.getFlashcardByIdSync(cardId)
                StudioFlashcardEntity(
                    cardId = cardId,
                    packageId = data["packageId"] as? String ?: return@mapNotNull null,
                    linkedScheduleTopicId = data["linkedScheduleTopicId"] as? String,
                    subjectId = data["subjectId"] as? String ?: "subj_general",
                    subjectName = data["subjectName"] as? String ?: "",
                    chapterTitle = data["chapterTitle"] as? String ?: "",
                    topicTitle = data["topicTitle"] as? String ?: "",
                    category = data["category"] as? String ?: AiFlashcardCategory.QA_CARD.name,
                    frontQuestion = data["frontQuestion"] as? String ?: "",
                    backAnswer = data["backAnswer"] as? String ?: "",
                    sourcePageRef = (data["sourcePageRef"] as? Number)?.toInt(),
                    uploadedSourceBasis = data["uploadedSourceBasis"] as? String ?: "",
                    isAiSupplementary = data["isAiSupplementary"] as? Boolean ?: false,
                    isPublished = data["isPublished"] as? Boolean ?: false,
                    isDifficult = local?.isDifficult ?: false,
                    repetitions = local?.repetitions ?: 0,
                    intervalDays = local?.intervalDays ?: 0,
                    easeFactor = local?.easeFactor ?: 2.5f,
                    lapseCount = local?.lapseCount ?: 0,
                    nextReviewAtEpochMs = local?.nextReviewAtEpochMs ?: System.currentTimeMillis(),
                    lastReviewedAtEpochMs = local?.lastReviewedAtEpochMs,
                    createdAtEpochMs = (data["createdAtEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                    synced = true
                )
            }
            if (cards.isNotEmpty()) dao.upsertFlashcards(cards)
        }.onFailure { err ->
            Log.w(TAG, "Cloud sync skipped/offline: ${err.message}")
        }
    }

    // --- Helpers ---
    private suspend fun persistPageAsset(
        packageId: String,
        pageOrder: Int,
        input: UploadFileInput,
        nowMs: Long
    ): Pair<NotePageAsset, String> {
        val pageId = "pg_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val safeName = input.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        val targetFile = File(notesStorageDir(packageId), "${pageOrder}_${pageId}_$safeName")
        targetFile.writeBytes(input.bytes)

        val checksum = sha256Hex(input.bytes)
        var storagePath = ""
        var downloadUrl = ""
        var notice = ""

        val firebaseStorage = storage
        if (firebaseStorage != null) {
            runCatching {
                val path = "aiNotesStudio/$packageId/pages/${pageId}_$safeName"
                val ref = firebaseStorage.reference.child(path)
                ref.putBytes(input.bytes).await()
                downloadUrl = ref.downloadUrl.await().toString()
                storagePath = path
            }.onFailure { err ->
                Log.w(TAG, "Firebase Storage unavailable; retained securely in local app storage", err)
                notice = "Saved securely on-device & metadata in Firestore (Firebase Storage bucket not activated; zero paid billing incurred)."
            }
        }

        val asset = NotePageAsset(
            pageId = pageId,
            pageOrder = pageOrder,
            fileName = input.fileName,
            mimeType = input.mimeType,
            localFilePath = targetFile.absolutePath,
            storagePath = storagePath,
            downloadUrl = downloadUrl,
            fileSizeBytes = input.bytes.size.toLong(),
            sha256Checksum = checksum,
            uploadedAtEpochMs = nowMs
        )
        return asset to notice
    }

    private suspend fun recordVersion(
        packageId: String,
        versionNumber: Int,
        action: String,
        actorUid: String,
        actorName: String,
        summary: String,
        snapshotJson: String,
        timestampMs: Long
    ) {
        val v = StudyMaterialVersionEntity(
            versionId = "ver_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            packageId = packageId,
            versionNumber = versionNumber,
            action = action,
            actorUid = actorUid,
            actorName = actorName,
            summary = summary,
            snapshotJson = snapshotJson,
            timestampEpochMs = timestampMs,
            synced = false
        )
        dao.insertVersion(v)
        runCatching {
            firestore?.collection("ai_study_material_versions")?.document(v.versionId)?.set(
                mapOf(
                    "versionId" to v.versionId,
                    "packageId" to v.packageId,
                    "versionNumber" to v.versionNumber,
                    "action" to v.action,
                    "actorUid" to v.actorUid,
                    "actorName" to v.actorName,
                    "summary" to v.summary,
                    "timestampEpochMs" to v.timestampEpochMs
                ),
                SetOptions.merge()
            )?.await()
        }
    }

    private suspend fun pushPackageToCloudSafe(entity: StudyMaterialPackageEntity) {
        val db = firestore ?: return
        runCatching {
            val payload = hashMapOf<String, Any?>(
                "packageId" to entity.packageId,
                "mbbsYearId" to entity.mbbsYearId,
                "mbbsYearLabel" to entity.mbbsYearLabel,
                "subjectId" to entity.subjectId,
                "subjectName" to entity.subjectName,
                "unitTitle" to entity.unitTitle,
                "chapterTitle" to entity.chapterTitle,
                "topicTitle" to entity.topicTitle,
                "subtopicTitle" to entity.subtopicTitle,
                "linkedScheduleTopicId" to entity.linkedScheduleTopicId,
                "linkedSyllabusTopicId" to entity.linkedSyllabusTopicId,
                "sourceType" to entity.sourceType,
                "workflowStatus" to entity.workflowStatus,
                "versionNumber" to entity.versionNumber,
                "pagesJson" to entity.pagesJson,
                "ocrExtractionJson" to entity.ocrExtractionJson,
                "examNotesJson" to entity.examNotesJson,
                "configuredMarkPatternsJson" to entity.configuredMarkPatternsJson,
                "storageNotice" to entity.storageNotice,
                "createdByAdminUid" to entity.createdByAdminUid,
                "createdAtEpochMs" to entity.createdAtEpochMs,
                "updatedAtEpochMs" to entity.updatedAtEpochMs,
                "approvedByAdminUid" to entity.approvedByAdminUid,
                "approvedAtEpochMs" to entity.approvedAtEpochMs,
                "publishedAtEpochMs" to entity.publishedAtEpochMs,
                "withdrawnAtEpochMs" to entity.withdrawnAtEpochMs,
                "withdrawnReason" to entity.withdrawnReason
            )
            db.collection("ai_study_materials").document(entity.packageId).set(payload, SetOptions.merge()).await()
            dao.upsertPackage(entity.copy(synced = true))
        }.onFailure { err ->
            Log.w(TAG, "Cloud package sync deferred: ${err.message}")
        }
    }

    private suspend fun pushFlashcardsToCloudSafe(cards: List<StudioFlashcardEntity>) {
        val db = firestore ?: return
        runCatching {
            cards.forEach { c ->
                db.collection("ai_study_flashcards").document(c.cardId).set(
                    mapOf(
                        "cardId" to c.cardId,
                        "packageId" to c.packageId,
                        "linkedScheduleTopicId" to c.linkedScheduleTopicId,
                        "subjectId" to c.subjectId,
                        "subjectName" to c.subjectName,
                        "chapterTitle" to c.chapterTitle,
                        "topicTitle" to c.topicTitle,
                        "category" to c.category,
                        "frontQuestion" to c.frontQuestion,
                        "backAnswer" to c.backAnswer,
                        "sourcePageRef" to c.sourcePageRef,
                        "uploadedSourceBasis" to c.uploadedSourceBasis,
                        "isAiSupplementary" to c.isAiSupplementary,
                        "isPublished" to c.isPublished,
                        "createdAtEpochMs" to c.createdAtEpochMs
                    ),
                    SetOptions.merge()
                ).await()
            }
        }
    }

    private suspend fun pushProgressToCloudSafe(prog: StudentTopicMaterialProgressEntity) {
        val db = firestore ?: return
        runCatching {
            db.collection("student_material_progress").document(prog.progressId).set(
                mapOf(
                    "progressId" to prog.progressId,
                    "studentUid" to prog.studentUid,
                    "packageId" to prog.packageId,
                    "scheduleTopicId" to prog.scheduleTopicId,
                    "notesRevised" to prog.notesRevised,
                    "originalNotesViewed" to prog.originalNotesViewed,
                    "markWisePracticedCount" to prog.markWisePracticedCount,
                    "recallQuestionsAnswered" to prog.recallQuestionsAnswered,
                    "flashcardsReviewedCount" to prog.flashcardsReviewedCount,
                    "revisionCount" to prog.revisionCount,
                    "lastStudiedAtEpochMs" to prog.lastStudiedAtEpochMs
                ),
                SetOptions.merge()
            ).await()
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun decodePages(raw: String): List<NotePageAsset> =
        runCatching { json.decodeFromString<List<NotePageAsset>>(raw) }.getOrDefault(emptyList())

    private fun decodeOcr(raw: String?): OcrExtractionPayload? =
        raw?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<OcrExtractionPayload>(it) }.getOrNull() }

    private fun decodeExamNotes(raw: String?): ExamOrientedNotesBundle? =
        raw?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<ExamOrientedNotesBundle>(it) }.getOrNull() }

    private fun decodeMarkPatterns(raw: String): List<Int> =
        runCatching { json.decodeFromString<List<Int>>(raw) }.getOrDefault(listOf(2, 5, 10, 15))

    private fun StudyMaterialPackageEntity.toDomain(flashcardCount: Int): StudyMaterialPackage =
        StudyMaterialPackage(
            packageId = packageId,
            mbbsYearId = mbbsYearId,
            mbbsYearLabel = mbbsYearLabel,
            subjectId = subjectId,
            subjectName = subjectName,
            unitTitle = unitTitle,
            chapterTitle = chapterTitle,
            topicTitle = topicTitle,
            subtopicTitle = subtopicTitle,
            linkedScheduleTopicId = linkedScheduleTopicId,
            linkedSyllabusTopicId = linkedSyllabusTopicId,
            sourceType = NotesUploadSourceType.fromRaw(sourceType),
            workflowStatus = NotesStudioWorkflowStatus.fromRaw(workflowStatus),
            versionNumber = versionNumber,
            pages = decodePages(pagesJson).sortedBy { it.pageOrder },
            ocrExtraction = decodeOcr(ocrExtractionJson),
            examNotes = decodeExamNotes(examNotesJson),
            configuredMarkPatterns = decodeMarkPatterns(configuredMarkPatternsJson),
            storageNotice = storageNotice,
            createdByAdminUid = createdByAdminUid,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            approvedByAdminUid = approvedByAdminUid,
            approvedAtEpochMs = approvedAtEpochMs,
            publishedAtEpochMs = publishedAtEpochMs,
            withdrawnAtEpochMs = withdrawnAtEpochMs,
            withdrawnReason = withdrawnReason,
            flashcardCount = flashcardCount
        )

    private fun StudyMaterialVersionEntity.toDomain(): StudyMaterialVersionRecord =
        StudyMaterialVersionRecord(
            versionId = versionId,
            packageId = packageId,
            versionNumber = versionNumber,
            action = action,
            actorUid = actorUid,
            actorName = actorName,
            summary = summary,
            timestampEpochMs = timestampEpochMs
        )

    private fun StudioFlashcardEntity.toDomain(): StudioFlashcard =
        StudioFlashcard(
            cardId = cardId,
            packageId = packageId,
            linkedScheduleTopicId = linkedScheduleTopicId,
            subjectId = subjectId,
            subjectName = subjectName,
            chapterTitle = chapterTitle,
            topicTitle = topicTitle,
            category = AiFlashcardCategory.fromRaw(category),
            frontQuestion = frontQuestion,
            backAnswer = backAnswer,
            sourcePageRef = sourcePageRef,
            uploadedSourceBasis = uploadedSourceBasis,
            isAiSupplementary = isAiSupplementary,
            isPublished = isPublished,
            isDifficult = isDifficult,
            repetitions = repetitions,
            intervalDays = intervalDays,
            easeFactor = easeFactor,
            lapseCount = lapseCount,
            nextReviewAtEpochMs = nextReviewAtEpochMs,
            lastReviewedAtEpochMs = lastReviewedAtEpochMs,
            createdAtEpochMs = createdAtEpochMs
        )

    private fun StudentTopicMaterialProgressEntity.toDomain(): StudentTopicMaterialProgress =
        StudentTopicMaterialProgress(
            progressId = progressId,
            studentUid = studentUid,
            packageId = packageId,
            scheduleTopicId = scheduleTopicId,
            notesRevised = notesRevised,
            originalNotesViewed = originalNotesViewed,
            markWisePracticedCount = markWisePracticedCount,
            recallQuestionsAnswered = recallQuestionsAnswered,
            flashcardsReviewedCount = flashcardsReviewedCount,
            revisionCount = revisionCount,
            lastStudiedAtEpochMs = lastStudiedAtEpochMs
        )

    companion object {
        const val MAX_PAGES_PER_UPLOAD = 12
        const val MAX_FILE_SIZE_BYTES = 15 * 1024 * 1024
    }
}
