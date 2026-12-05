package com.example.data.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.domain.model.AssessmentKind
import com.example.domain.model.PostTestReviewBundle
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates an official MED SIGN Examination Report & Evaluated Answer Summary PDF
 * for Admin-approved & published daily theory tests and formal examinations.
 * Strictly refuses unpublished / provisional submissions.
 */
object PostTestReportPdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 38f
    private const val MARGIN_TOP = 44f
    private const val MARGIN_BOTTOM = 46f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)

    fun exportToStream(
        bundle: PostTestReviewBundle,
        outputStream: OutputStream
    ): Result<Int> {
        if (!bundle.submission.isPublishedToStudent) {
            return Result.failure(
                IllegalStateException("Only Administrator-approved and published examinations can be exported.")
            )
        }
        val nativeAttempt = runCatching { exportWithAndroidPdfDocument(bundle, outputStream) }
        if (nativeAttempt.isSuccess) return nativeAttempt
        return runCatching { exportWithFallbackPdf14(bundle, outputStream) }
    }

    private fun exportWithAndroidPdfDocument(
        bundle: PostTestReviewBundle,
        outputStream: OutputStream
    ): Int {
        val document = PdfDocument()
        try {
            val sub = bundle.submission
            val kindLabel = if (sub.assessmentKind == AssessmentKind.FORMAL_EXAM) {
                "Formal Examination Report & Answer Sheet Summary"
            } else {
                "Daily Theory Test Report & Answer Sheet Summary"
            }

            val bannerPaint = Paint().apply {
                color = Color.rgb(11, 37, 69)
                style = Paint.Style.FILL
            }
            val accentBarPaint = Paint().apply {
                color = Color.rgb(45, 212, 191)
                style = Paint.Style.FILL
            }
            val bannerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bannerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(204, 242, 238)
                textSize = 9.2f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(13, 115, 119)
                textSize = 11.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val strongPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 9.4f
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 8.8f
            }
            val boxFillPaint = Paint().apply {
                color = Color.rgb(241, 245, 249)
                style = Paint.Style.FILL
            }
            val boxStrokePaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val dividerPaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 0.8f
            }

            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = MARGIN_TOP

            fun finishPageAndStartNew() {
                drawFooter(canvas, pageNumber, sub.receiptCode, mutedPaint)
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN_TOP
            }

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    finishPageAndStartNew()
                }
            }

            fun drawWrapped(text: String, paint: Paint, indent: Float = 0f, lineSpacing: Float = 13.5f) {
                val maxWidth = CONTENT_WIDTH - indent
                val lines = wrapText(text, paint, maxWidth)
                for (line in lines) {
                    ensureSpace(lineSpacing)
                    canvas.drawText(line, MARGIN_X + indent, y, paint)
                    y += lineSpacing
                }
            }

            // Official MED SIGN Navy-Teal Banner
            canvas.drawRect(MARGIN_X, y - 16f, PAGE_WIDTH - MARGIN_X, y + 32f, bannerPaint)
            canvas.drawRect(MARGIN_X, y + 32f, PAGE_WIDTH - MARGIN_X, y + 35f, accentBarPaint)
            canvas.drawText("MED SIGN — $kindLabel", MARGIN_X + 12f, y + 4f, bannerTitlePaint)
            val generatedAt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())
            canvas.drawText(
                "Official Admin-Approved Result Certificate  •  Receipt ${sub.receiptCode}  •  $generatedAt",
                MARGIN_X + 12f,
                y + 21f,
                bannerSubPaint
            )
            y += 50f

            // Result Summary Box
            ensureSpace(78f)
            val boxRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 70f)
            canvas.drawRoundRect(boxRect, 6f, 6f, boxFillPaint)
            canvas.drawRoundRect(boxRect, 6f, 6f, boxStrokePaint)
            val approvedMarks = sub.finalApprovedMarks ?: 0.0
            val maxMarks = sub.maxMarks.coerceAtLeast(1)
            val pct = ((approvedMarks / maxMarks.toDouble()) * 100.0).toInt()
            canvas.drawText(
                "Student: ${sub.studentName}   |   Subject: ${sub.subjectName}   |   Title: ${sub.assessmentTitle}",
                MARGIN_X + 12f,
                y + 18f,
                strongPaint
            )
            canvas.drawText(
                "Official Approved Score: ${String.format(Locale.US, "%.1f", approvedMarks)} / $maxMarks ($pct%)   |   Status: Verified & Published",
                MARGIN_X + 12f,
                y + 36f,
                strongPaint
            )
            val totalSheetsCount = sub.uploadedSheets.size + sub.answers.sumOf { it.attachedPages.size }
            canvas.drawText(
                "Original Answer Sheets Preserved: $totalSheetsCount page(s)   |   Checksum: ${sub.originalSubmissionChecksum.take(16)}",
                MARGIN_X + 12f,
                y + 54f,
                mutedPaint
            )
            y += 86f

            val adminRemarks = sub.adminReview?.overallAdminRemarks.orEmpty()
            if (adminRemarks.isNotBlank()) {
                drawWrapped("Faculty Remarks: $adminRemarks", bodyPaint)
                y += 6f
            }

            // Question-wise Evaluation & Answer Summary
            canvas.drawText("Question-Wise Evaluation & Mistake Analysis", MARGIN_X, y, sectionPaint)
            y += 6f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
            y += 14f

            val evalByQid = sub.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
            val answerByQid = sub.answers.associateBy { it.questionId }
            val overrideByQid = sub.adminReview?.questionOverrides?.associateBy { it.questionId }.orEmpty()

            bundle.questions.forEachIndexed { idx, q ->
                ensureSpace(44f)
                val qEval = evalByQid[q.id]
                val qOverride = overrideByQid[q.id]
                val awarded = qOverride?.finalApprovedMarks ?: qEval?.aiMarksAwarded ?: 0.0
                drawWrapped(
                    "Q${idx + 1}. ${q.questionText}  [${String.format(Locale.US, "%.1f", awarded)} / ${q.maxMarks} marks]",
                    strongPaint,
                    lineSpacing = 14f
                )
                val studentAnswer = answerByQid[q.id]?.typedAnswer?.trim().orEmpty()
                if (studentAnswer.isNotBlank()) {
                    drawWrapped("Submitted Answer: $studentAnswer", bodyPaint, indent = 8f)
                }
                qEval?.correctPoints?.takeIf { it.isNotEmpty() }?.let { pts ->
                    drawWrapped("Correct Points: ${pts.joinToString("; ")}", bodyPaint, indent = 8f)
                }
                qEval?.missingPoints?.takeIf { it.isNotEmpty() }?.let { pts ->
                    drawWrapped("Missing Points: ${pts.joinToString("; ")}", bodyPaint, indent = 8f)
                }
                qEval?.improvementSuggestions?.takeIf { it.isNotEmpty() }?.let { tips ->
                    drawWrapped("Improvement Guidance: ${tips.joinToString("; ")}", mutedPaint, indent = 8f)
                }
                y += 8f
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
                y += 12f
            }

            drawFooter(canvas, pageNumber, sub.receiptCode, mutedPaint)
            document.finishPage(page)
            document.writeTo(outputStream)
            return pageNumber
        } finally {
            document.close()
        }
    }

    private fun exportWithFallbackPdf14(
        bundle: PostTestReviewBundle,
        outputStream: OutputStream
    ): Int {
        val sub = bundle.submission
        val lines = buildList {
            add("MED SIGN — Official Examination Report & Answer Sheet Summary")
            add("Student: ${sub.studentName} | Subject: ${sub.subjectName} | Receipt: ${sub.receiptCode}")
            add("Assessment: ${sub.assessmentTitle} | Approved Score: ${sub.finalApprovedMarks ?: 0.0} / ${sub.maxMarks}")
            val totalSheets = sub.uploadedSheets.size + sub.answers.sumOf { it.attachedPages.size }
            add("Original Answer Sheets: $totalSheets | Checksum: ${sub.originalSubmissionChecksum.take(16)}")
            bundle.questions.forEachIndexed { idx, q ->
                add("Q${idx + 1}: ${q.questionText} (${q.maxMarks}M)")
            }
            add("Issued by MED SIGN Academic Examination Portal")
        }
        val streamContent = buildString {
            append("BT\n/F1 10 Tf\n36 800 Td\n14 TL\n")
            lines.forEach { line ->
                val escaped = line
                    .replace("\\", "\\\\")
                    .replace("(", "\\(")
                    .replace(")", "\\)")
                    .replace(Regex("[^\\x20-\\x7E]"), "-")
                append("($escaped) Tj T*\n")
            }
            append("ET\n")
        }
        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
            "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
            "5 0 obj\n<< /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamContent\nendstream\nendobj\n"
        )
        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf(0)
        objects.forEach { obj ->
            offsets.add(sb.toString().toByteArray(Charsets.US_ASCII).size)
            sb.append(obj)
        }
        val xrefStart = sb.toString().toByteArray(Charsets.US_ASCII).size
        sb.append("xref\n0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        for (i in 1..objects.size) {
            sb.append(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
        outputStream.write(sb.toString().toByteArray(Charsets.US_ASCII))
        outputStream.flush()
        return 1
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int, receiptCode: String, paint: Paint) {
        canvas.drawText(
            "MED SIGN Official Examination Report • Receipt $receiptCode • Page $pageNumber",
            MARGIN_X,
            PAGE_HEIGHT - 20f,
            paint
        )
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        text.split('\n').forEach { paragraph ->
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                result.add("")
            } else {
                var current = StringBuilder(words.first())
                for (i in 1 until words.size) {
                    val candidate = "$current ${words[i]}"
                    if (paint.measureText(candidate) <= maxWidth) {
                        current.append(' ').append(words[i])
                    } else {
                        result.add(current.toString())
                        current = StringBuilder(words[i])
                    }
                }
                result.add(current.toString())
            }
        }
        return result
    }
}
