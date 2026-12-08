package com.example.data.academic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.R
import com.example.data.pdf.LargePdfPageExtractor
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.UploadedSheetPage
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.io.File

data class SheetBlobSyncResult(
    val totalSheets: Int,
    val uploadedOrVerifiedCount: Int,
    val missingLocalCount: Int,
    val lastError: String? = null
)

/**
 * Cross-device handwritten answer sheet sync stored directly in Firestore under:
 *   assessmentSubmissions/{submissionId}/sheetBlobs/{sheetId}
 *
 * Each page is adaptively compressed to <= 480 KB JPEG (or compact PDF) so every page
 * stays safely under Firestore's 1 MiB per-document limit and works reliably across
 * Student, Admin, and Parent phones without requiring a separate Firebase Storage bucket.
 */
object FirestoreSheetBlobStore {
    private const val TAG = "SheetBlobStore"
    private const val MAX_RAW_BYTES = 480 * 1024 // ~640 KB Base64 (< 850 KB rule cap & 1 MiB Firestore limit)

    fun blobDocId(page: UploadedSheetPage): String {
        val hash = page.sha256Checksum.trim().replace(Regex("[^a-zA-Z0-9]"), "")
        if (hash.length >= 12) {
            return "sha_${hash.take(40)}"
        }
        val cleanName = page.fileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
        return "p_${page.pageOrder.coerceIn(1, 100)}_${cleanName.ifBlank { "sheet" }}"
    }

    fun getFirestore(context: Context): FirebaseFirestore? {
        return runCatching {
            val appCtx = context.applicationContext ?: context
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                FirebaseApp.initializeApp(appCtx)
            }
            val dbId = appCtx.getString(R.string.firestore_database_id).trim()
            if (dbId.isNotBlank()) FirebaseFirestore.getInstance(dbId) else FirebaseFirestore.getInstance()
        }.getOrNull()
    }

    fun collectUniquePages(submission: AssessmentSubmission): List<UploadedSheetPage> {
        val combined = buildList {
            addAll(submission.uploadedSheets)
            submission.answers.forEach { ans -> addAll(ans.attachedPages) }
        }
        val unique = linkedMapOf<String, UploadedSheetPage>()
        combined.sortedBy { it.pageOrder }.forEach { page ->
            val key = blobDocId(page)
            if (!unique.containsKey(key)) {
                unique[key] = page
            }
        }
        return unique.values.toList()
    }

    suspend fun uploadSubmissionSheetBlobs(
        context: Context,
        db: FirebaseFirestore,
        submission: AssessmentSubmission,
        effectiveStudentUid: String
    ): SheetBlobSyncResult {
        val pages = collectUniquePages(submission)
        if (pages.isEmpty()) {
            return SheetBlobSyncResult(totalSheets = 0, uploadedOrVerifiedCount = 0, missingLocalCount = 0)
        }

        val blobsCol = db.collection("assessmentSubmissions")
            .document(submission.id)
            .collection("sheetBlobs")

        var okCount = 0
        var missingLocal = 0
        var lastError: String? = null

        for (page in pages.take(25)) {
            val docId = blobDocId(page)
            val docRef = blobsCol.document(docId)

            // Skip if already present in Firestore
            val alreadyExists = runCatching { docRef.get().await().exists() }.getOrDefault(false)
            if (alreadyExists) {
                okCount++
                continue
            }

            val encoded = encodeLocalSheetForFirestore(context, page)
            if (encoded == null) {
                missingLocal++
                continue
            }

            val (bytes, mimeType) = encoded
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val payload = mapOf(
                "studentUid" to effectiveStudentUid.take(128),
                "pageOrder" to page.pageOrder.coerceIn(1, 100),
                "fileName" to page.fileName.take(180).ifBlank { "sheet_${page.pageOrder}.jpg" },
                "mimeType" to mimeType,
                "sha256Checksum" to page.sha256Checksum.take(128),
                "dataBase64" to b64,
                "byteSize" to bytes.size,
                "uploadedAtEpochMs" to System.currentTimeMillis()
            )
            runCatching {
                docRef.set(payload).await()
                okCount++
            }.onFailure { err ->
                lastError = err.localizedMessage ?: err::class.simpleName
                Log.w(TAG, "Failed uploading sheetBlob $docId for ${submission.id}: $lastError", err)
            }
        }

        return SheetBlobSyncResult(
            totalSheets = pages.size,
            uploadedOrVerifiedCount = okCount,
            missingLocalCount = missingLocal,
            lastError = lastError
        )
    }

    suspend fun fetchSheetBlobBytes(
        context: Context,
        submissionId: String,
        page: UploadedSheetPage
    ): Pair<ByteArray, String>? {
        if (submissionId.isBlank()) return null
        val docId = blobDocId(page)
        val cacheDir = File(context.cacheDir, "medas_sheet_blobs/$submissionId").apply { mkdirs() }
        val cachedJpg = File(cacheDir, "$docId.jpg")
        val cachedPdf = File(cacheDir, "$docId.pdf")
        if (cachedJpg.exists() && cachedJpg.length() > 0L) {
            return runCatching { cachedJpg.readBytes() to "image/jpeg" }.getOrNull()
        }
        if (cachedPdf.exists() && cachedPdf.length() > 0L) {
            return runCatching { cachedPdf.readBytes() to "application/pdf" }.getOrNull()
        }

        val db = getFirestore(context) ?: return null
        val blobsCol = db.collection("assessmentSubmissions")
            .document(submissionId)
            .collection("sheetBlobs")

        val snap = runCatching {
            val direct = blobsCol.document(docId).get().await()
            if (direct.exists()) {
                direct
            } else {
                // Fallback match by fileName + pageOrder if checksum differed or was empty
                val allDocs = blobsCol.get().await().documents
                allDocs.firstOrNull { d ->
                    val sha = d.getString("sha256Checksum").orEmpty()
                    val name = d.getString("fileName").orEmpty()
                    val order = (d.getLong("pageOrder") ?: -1L).toInt()
                    (page.sha256Checksum.isNotBlank() && sha == page.sha256Checksum) ||
                        (name.equals(page.fileName, ignoreCase = true) && order == page.pageOrder) ||
                        name.equals(page.fileName, ignoreCase = true)
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed fetching sheetBlob $docId for $submissionId: ${err.message}")
        }.getOrNull() ?: return null

        val b64 = snap.getString("dataBase64").orEmpty()
        if (b64.isBlank()) return null
        val mime = snap.getString("mimeType").orEmpty().ifBlank { "image/jpeg" }
        val decoded = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: return null
        if (decoded.isEmpty()) return null

        // Cache locally on this device (Admin / Parent phone)
        runCatching {
            val target = if (mime == "application/pdf") cachedPdf else cachedJpg
            target.writeBytes(decoded)
        }
        return decoded to mime
    }

    private suspend fun encodeLocalSheetForFirestore(
        context: Context,
        page: UploadedSheetPage
    ): Pair<ByteArray, String>? {
        val raw = readLocalBytes(context, page.localUri) ?: return null
        if (raw.isEmpty()) return null

        val isPdf = page.mimeType.equals("application/pdf", ignoreCase = true) ||
            page.fileName.endsWith(".pdf", ignoreCase = true)

        if (isPdf) {
            if (raw.size <= MAX_RAW_BYTES) {
                return raw to "application/pdf"
            }
            // Large PDF: render page 1 to compressed JPEG so Admin & AI can read it cleanly
            val uri = Uri.parse(page.localUri)
            val firstBmp = runCatching {
                LargePdfPageExtractor.extractSelectedPages(context, uri, 1, 1)
                    .getOrNull()?.firstOrNull()
            }.getOrNull()
            if (firstBmp != null) {
                return try {
                    compressBitmapToLimit(firstBmp)?.let { it to "image/jpeg" }
                } finally {
                    if (!firstBmp.isRecycled) firstBmp.recycle()
                }
            }
            return null
        }

        // Image file: decode & adaptively compress JPEG to <= MAX_RAW_BYTES
        val compressed = compressImageBytesToLimit(raw) ?: return null
        return compressed to "image/jpeg"
    }

    private fun readLocalBytes(context: Context, localUriStr: String): ByteArray? {
        if (localUriStr.isBlank()) return null
        return runCatching {
            val uri = Uri.parse(localUriStr)
            if (uri.scheme == "file" && uri.path != null) {
                val f = File(uri.path!!)
                if (f.exists()) f.readBytes() else null
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
        }.getOrNull()
    }

    private fun compressImageBytesToLimit(raw: ByteArray): ByteArray? {
        val maxDims = listOf(1280, 1024, 860)
        val qualities = listOf(76, 62, 50, 40)

        for (maxDim in maxDims) {
            val bmp = decodeSampledBitmap(raw, maxDim) ?: return null
            try {
                for (q in qualities) {
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
                    val candidate = out.toByteArray()
                    if (candidate.isNotEmpty() && candidate.size <= MAX_RAW_BYTES) {
                        return candidate
                    }
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        return null
    }

    private fun compressBitmapToLimit(bmp: Bitmap): ByteArray? {
        val qualities = listOf(74, 60, 48, 38)
        for (q in qualities) {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
            val candidate = out.toByteArray()
            if (candidate.isNotEmpty() && candidate.size <= MAX_RAW_BYTES) {
                return candidate
            }
        }
        return null
    }

    private fun decodeSampledBitmap(raw: ByteArray, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
        }.getOrNull()
    }
}
