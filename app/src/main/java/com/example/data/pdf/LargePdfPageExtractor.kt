package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.data.ai.SmartExamNoteGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

data class PdfDocumentMetadata(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val requiresPageRange: Boolean
) {
    val sizeMbLabel: String
        get() = if (sizeBytes > 0L) {
            val mb = sizeBytes / (1024.0 * 1024.0)
            if (mb >= 10.0) "${mb.roundToInt()} MB" else String.format(Locale.US, "%.1f MB", mb)
        } else {
            "Large PDF"
        }
}

object LargePdfPageExtractor {
    const val MAX_PAGES_PER_EXTRACTION = 10
    private const val PREVIEW_MAX_WIDTH_PX = 640
    private const val EXTRACTION_MAX_WIDTH_PX = 1080

    suspend fun inspectPdf(context: Context, uri: Uri): Result<PdfDocumentMetadata> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (displayName, reportedSize) = queryNameAndSize(context, uri)
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalStateException("Unable to open the selected PDF file.")
                pfd.use { descriptor ->
                    val actualSize = if (reportedSize > 0L) reportedSize else descriptor.statSize.coerceAtLeast(0L)
                    val pageCount = PdfRenderer(descriptor).use { renderer ->
                        renderer.pageCount
                    }
                    if (pageCount <= 0) {
                        throw IllegalArgumentException("The selected PDF contains 0 readable pages.")
                    }
                    PdfDocumentMetadata(
                        uri = uri,
                        displayName = displayName ?: "Study Notes PDF",
                        sizeBytes = actualSize,
                        pageCount = pageCount,
                        requiresPageRange = actualSize <= 0L || actualSize > SmartExamNoteGenerator.MAX_PDF_BYTES
                    )
                }
            }
        }

    suspend fun renderPreviewThumbnail(
        context: Context,
        uri: Uri,
        pageNumberOneBased: Int
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalStateException("Unable to open PDF for preview.")
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val idx = (pageNumberOneBased - 1).coerceIn(0, renderer.pageCount - 1)
                    renderSinglePage(renderer, idx, PREVIEW_MAX_WIDTH_PX)
                }
            }
        }
    }

    suspend fun extractSelectedPages(
        context: Context,
        uri: Uri,
        startPageOneBased: Int,
        endPageOneBased: Int
    ): Result<List<Bitmap>> = withContext(Dispatchers.IO) {
        runCatching {
            validatePageRange(startPageOneBased, endPageOneBased, Int.MAX_VALUE)
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalStateException("Unable to open the selected PDF file.")
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    validatePageRange(startPageOneBased, endPageOneBased, renderer.pageCount)
                    val pages = mutableListOf<Bitmap>()
                    for (pageNum in startPageOneBased..endPageOneBased) {
                        pages.add(renderSinglePage(renderer, pageNum - 1, EXTRACTION_MAX_WIDTH_PX))
                    }
                    pages
                }
            }
        }
    }

    fun validatePageRange(startPageOneBased: Int, endPageOneBased: Int, totalPages: Int) {
        require(startPageOneBased >= 1) { "Start page must be at least 1." }
        require(endPageOneBased >= startPageOneBased) { "End page must be >= Start page." }
        if (totalPages != Int.MAX_VALUE) {
            require(endPageOneBased <= totalPages) {
                "End page ($endPageOneBased) exceeds PDF page count ($totalPages)."
            }
        }
        val count = endPageOneBased - startPageOneBased + 1
        require(count <= MAX_PAGES_PER_EXTRACTION) {
            "Select up to $MAX_PAGES_PER_EXTRACTION pages per topic extraction (selected $count pages)."
        }
    }

    private fun renderSinglePage(
        renderer: PdfRenderer,
        pageIndexZeroBased: Int,
        targetMaxWidthPx: Int
    ): Bitmap {
        return renderer.openPage(pageIndexZeroBased).use { page ->
            val scale = (targetMaxWidthPx.toFloat() / page.width.coerceAtLeast(1)).coerceIn(0.6f, 2.0f)
            val width = (page.width * scale).roundToInt().coerceAtLeast(1)
            val height = (page.height * scale).roundToInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    private fun queryNameAndSize(context: Context, uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }
}
