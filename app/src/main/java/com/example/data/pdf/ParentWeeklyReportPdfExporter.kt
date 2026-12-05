package com.example.data.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.domain.model.ParentWeeklyReportDetail
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date

object ParentWeeklyReportPdfExporter {
    private const val PAGE_WIDTH = 595 // A4 width in PostScript points (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 height
    private const val MARGIN_X = 38f
    private const val MARGIN_TOP = 44f
    private const val MARGIN_BOTTOM = 46f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)

    fun exportToCacheFile(
        context: Context,
        report: ParentWeeklyReportDetail
    ): Result<File> {
        return runCatching {
            val exportDir = File(context.cacheDir, "parent_reports").apply { mkdirs() }
            val safeStudent = report.studentCode.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "student" }
            val file = File(exportDir, "MED_SIGN_Weekly_Report_${safeStudent}_${report.endEpochDay}.pdf")
            FileOutputStream(file).use { stream ->
                exportToStream(report, stream).getOrThrow()
            }
            file
        }
    }

    fun exportToStream(
        report: ParentWeeklyReportDetail,
        outputStream: OutputStream
    ): Result<Int> {
        val nativeAttempt = runCatching { exportWithAndroidPdfDocument(report, outputStream) }
        if (nativeAttempt.isSuccess) return nativeAttempt
        return runCatching { exportWithFallbackPdf14(report, outputStream) }
    }

    private fun exportWithAndroidPdfDocument(
        report: ParentWeeklyReportDetail,
        outputStream: OutputStream
    ): Int {
        val document = PdfDocument()
        try {
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(11, 37, 69)
                textSize = 16.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(13, 115, 119)
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val strongPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 10.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 9.6f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val warningPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(154, 52, 18)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val dividerPaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 0.8f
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

            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = MARGIN_TOP

            fun finishPageAndStartNew() {
                drawFooter(canvas, pageNumber, report, subtitlePaint)
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN_TOP
            }

            fun ensureSpace(neededHeight: Float) {
                if (y + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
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

            fun drawSectionHeader(title: String) {
                y += 6f
                ensureSpace(24f)
                canvas.drawText(title, MARGIN_X, y, sectionPaint)
                y += 5f
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
                y += 14f
            }

            // Official MED SIGN Navy-Teal Header Banner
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
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            canvas.drawRect(MARGIN_X, y - 16f, PAGE_WIDTH - MARGIN_X, y + 30f, bannerPaint)
            canvas.drawRect(MARGIN_X, y + 30f, PAGE_WIDTH - MARGIN_X, y + 33f, accentBarPaint)
            canvas.drawText("MED SIGN — Weekly Academic Monitoring Report", MARGIN_X + 12f, y + 4f, bannerTitlePaint)
            val generatedDate = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(report.generatedAtEpochMs))
            canvas.drawText(
                "Official Guardian Academic Summary  •  Generated $generatedDate",
                MARGIN_X + 12f,
                y + 20f,
                bannerSubPaint
            )
            y += 48f
            drawWrapped(
                "Student: ${report.studentName} (${report.studentCode})  •  Week: ${report.weekLabel}",
                strongPaint,
                lineSpacing = 14f
            )
            drawWrapped(
                "Authorized Guardian: ${report.guardianName} (${report.guardianRelationship})  •  Strictly Read-Only Report",
                subtitlePaint,
                lineSpacing = 13f
            )
            y += 6f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
            y += 14f

            // Executive Summary Box
            ensureSpace(92f)
            val boxRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 84f)
            canvas.drawRoundRect(boxRect, 6f, 6f, boxFillPaint)
            canvas.drawRoundRect(boxRect, 6f, 6f, boxStrokePaint)

            val completionPct = if (report.assignedTopicsCount > 0) {
                ((report.completedTopicsCount * 100.0) / report.assignedTopicsCount).toInt()
            } else 0
            val approvedAvgLabel = report.averageApprovedScorePercent?.let { "$it%" } ?: "Pending Admin Approval"
            val provisionalAvgLabel = report.averageAiProvisionalScorePercent?.let { "$it%" } ?: "None Pending"
            val deltaLabel = report.improvementDeltaPercent?.let {
                if (it >= 0) "+$it% vs previous week" else "$it% vs previous week"
            } ?: "First tracked week"

            var boxY = y + 18f
            canvas.drawText(
                "Topics Completed: ${report.completedTopicsCount} / ${report.assignedTopicsCount} ($completionPct%)   |   Overdue: ${report.overdueTopicsCount}",
                MARGIN_X + 12f,
                boxY,
                strongPaint
            )
            boxY += 16f
            canvas.drawText(
                "Test Participation: ${report.dailyTestsParticipated} Daily Test(s), ${report.formalExamsParticipated} Formal Exam(s)   |   Missed Tests: ${report.missedTestsCount}",
                MARGIN_X + 12f,
                boxY,
                bodyPaint
            )
            boxY += 16f
            canvas.drawText(
                "Admin-Approved Avg: $approvedAvgLabel   |   AI Provisional Avg (Unapproved): $provisionalAvgLabel",
                MARGIN_X + 12f,
                boxY,
                strongPaint
            )
            boxY += 16f
            canvas.drawText(
                "Trend: $deltaLabel   |   Exam Readiness: ${report.examReadinessScore}% (${report.examReadinessLabel})",
                MARGIN_X + 12f,
                boxY,
                bodyPaint
            )
            y += 96f

            drawWrapped(
                "Academic Integrity Note: Admin-Approved marks are official published scores verified by faculty. AI Provisional marks are preliminary estimates awaiting administrator review and are clearly separated.",
                subtitlePaint,
                lineSpacing = 12.5f
            )

            drawSectionHeader("1. Subject-Wise Academic Progress")
            if (report.subjectPerformance.isEmpty()) {
                drawWrapped("No subject schedule or assessment records recorded for this period yet.", bodyPaint)
            } else {
                report.subjectPerformance.forEach { subj ->
                    ensureSpace(34f)
                    val approvedStr = subj.averageApprovedPercent?.let { "Approved Avg: $it%" } ?: "Approved Avg: —"
                    val provStr = subj.averageAiProvisionalPercent?.let { "AI Provisional: $it%" } ?: "AI Provisional: —"
                    val trendStr = subj.trendDeltaPercent?.let { if (it >= 0) " (+$it%)" else " ($it%)" } ?: ""
                    drawWrapped(
                        "${subj.subjectName} — Syllabus: ${subj.completedTopics}/${subj.totalTopics} (${subj.completionPercent}%), Overdue: ${subj.overdueTopics}",
                        strongPaint,
                        lineSpacing = 13.5f
                    )
                    drawWrapped(
                        "   $approvedStr$trendStr   •   $provStr",
                        bodyPaint,
                        indent = 6f,
                        lineSpacing = 13f
                    )
                    y += 3f
                }
            }

            drawSectionHeader("2. Missed Activities & Overdue Topics")
            if (report.missedTopicsTitles.isEmpty() && report.missedTestsCount == 0) {
                drawWrapped("Excellent consistency — zero overdue topics or missed tests recorded this week.", bodyPaint)
            } else {
                if (report.missedTestsCount > 0) {
                    drawWrapped(
                        "Missed Scheduled Tests / Exams: ${report.missedTestsCount}",
                        warningPaint,
                        lineSpacing = 13.5f
                    )
                }
                report.missedTopicsTitles.take(12).forEach { topic ->
                    drawWrapped("• Overdue / Pending: $topic", bodyPaint, indent = 8f, lineSpacing = 13f)
                }
            }

            drawSectionHeader("3. Weak Topics & Repeated Mistakes")
            if (report.weakTopics.isEmpty() && report.repeatedMistakes.isEmpty()) {
                drawWrapped("No recurring weak topics or repeated evaluation errors detected in this period.", bodyPaint)
            } else {
                if (report.weakTopics.isNotEmpty()) {
                    drawWrapped("Topics Requiring Reinforcement:", strongPaint, lineSpacing = 13.5f)
                    report.weakTopics.take(8).forEach { weak ->
                        drawWrapped("• $weak", bodyPaint, indent = 8f, lineSpacing = 13f)
                    }
                    y += 4f
                }
                if (report.repeatedMistakes.isNotEmpty()) {
                    drawWrapped("Repeated Evaluation Gaps / Mistakes:", strongPaint, lineSpacing = 13.5f)
                    report.repeatedMistakes.take(8).forEach { gap ->
                        drawWrapped("• $gap", bodyPaint, indent = 8f, lineSpacing = 13f)
                    }
                }
            }

            drawSectionHeader("4. Recommended Revision Areas")
            if (report.recommendedRevisionAreas.isEmpty()) {
                drawWrapped("Continue following the daily scheduled topics and daily theory assessments.", bodyPaint)
            } else {
                report.recommendedRevisionAreas.forEachIndexed { index, area ->
                    drawWrapped("${index + 1}. $area", bodyPaint, indent = 4f, lineSpacing = 13.5f)
                }
            }

            drawFooter(canvas, pageNumber, report, subtitlePaint)
            document.finishPage(page)
            document.writeTo(outputStream)
            return pageNumber
        } finally {
            document.close()
        }
    }

    private fun exportWithFallbackPdf14(
        report: ParentWeeklyReportDetail,
        outputStream: OutputStream
    ): Int {
        val lines = buildList {
            add("MED SIGN — Weekly Academic Monitoring Report")
            add("Student: ${report.studentName} (${report.studentCode}) | Week: ${report.weekLabel}")
            add("Guardian: ${report.guardianName} (${report.guardianRelationship}) | Read-Only Report")
            add("Topics: ${report.completedTopicsCount}/${report.assignedTopicsCount} completed | Overdue: ${report.overdueTopicsCount}")
            add("Tests: ${report.dailyTestsParticipated} Daily, ${report.formalExamsParticipated} Formal | Missed: ${report.missedTestsCount}")
            add("Admin-Approved Avg: ${report.averageApprovedScorePercent?.let { "$it%" } ?: "Pending"} | AI Provisional Avg: ${report.averageAiProvisionalScorePercent?.let { "$it%" } ?: "None"}")
            add("Exam Readiness: ${report.examReadinessScore}% (${report.examReadinessLabel})")
            report.subjectPerformance.forEach { subj ->
                add("Subject ${subj.subjectName}: ${subj.completedTopics}/${subj.totalTopics} (${subj.completionPercent}%) | Approved: ${subj.averageApprovedPercent ?: "-"}% | AI Prov: ${subj.averageAiProvisionalPercent ?: "-"}%")
            }
            report.recommendedRevisionAreas.forEachIndexed { idx, rec ->
                add("Revision ${idx + 1}: $rec")
            }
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
            sb.append(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
        outputStream.write(sb.toString().toByteArray(Charsets.US_ASCII))
        outputStream.flush()
        return 1
    }

    private fun drawFooter(
        canvas: Canvas,
        pageNumber: Int,
        report: ParentWeeklyReportDetail,
        paint: Paint
    ) {
        canvas.drawText(
            "MED SIGN Parent Academic Monitoring • Confidential (${report.studentCode}) • Page $pageNumber",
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
