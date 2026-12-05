package com.example.data.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date

data class RevisionBookExportSection(
    val heading: String,
    val summary: String,
    val bulletPoints: List<String>,
    val keyTerms: List<String>
)

data class RevisionBookExportItem(
    val originalQuestion: String,
    val subjectName: String,
    val chapterTitle: String,
    val starMark: String,
    val marks: Int,
    val personalNotes: String,
    val level1Summary: String,
    val sections: List<RevisionBookExportSection>,
    val diagramTitles: List<String>,
    val vivaPearls: List<String>
)

object RevisionBookPdfExporter {
    private const val PAGE_WIDTH = 595 // A4 width in PostScript points (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 height
    private const val MARGIN_X = 40f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 46f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)

    fun exportToStream(
        items: List<RevisionBookExportItem>,
        studentName: String,
        universityName: String,
        outputStream: OutputStream
    ): Result<Int> {
        if (items.isEmpty()) {
            return Result.failure(IllegalArgumentException("No Revision Book entries to export."))
        }
        return runCatching {
            val document = PdfDocument()
            try {
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(11, 37, 69)
                    textSize = 16f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(71, 85, 105)
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                }
                val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(13, 115, 119)
                    textSize = 11.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val questionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(15, 23, 42)
                    textSize = 11f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(30, 41, 59)
                    textSize = 9.8f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                }
                val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(120, 53, 15)
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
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
                    drawFooter(canvas, pageNumber, subtitlePaint)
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

                fun drawWrapped(text: String, paint: Paint, indent: Float = 0f, lineSpacing: Float = 14f) {
                    val maxWidth = CONTENT_WIDTH - indent
                    val lines = wrapText(text, paint, maxWidth)
                    for (line in lines) {
                        ensureSpace(lineSpacing)
                        canvas.drawText(line, MARGIN_X + indent, y, paint)
                        y += lineSpacing
                    }
                }

                // Official MED SIGN Navy-Teal Header Banner on Page 1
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
                canvas.drawRect(MARGIN_X, y - 16f, PAGE_WIDTH - MARGIN_X, y + 32f, bannerPaint)
                canvas.drawRect(MARGIN_X, y + 32f, PAGE_WIDTH - MARGIN_X, y + 35f, accentBarPaint)
                canvas.drawText("MED SIGN — MBBS Revision Book", MARGIN_X + 12f, y + 4f, bannerTitlePaint)
                val dateLabel = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())
                val studentMeta = buildString {
                    if (studentName.isNotBlank()) append(studentName.trim()) else append("MBBS Student")
                    if (universityName.isNotBlank()) append(" • ${universityName.trim()}")
                    append(" • ${items.size} Saved Question(s) • Exported $dateLabel")
                }
                canvas.drawText(studentMeta, MARGIN_X + 12f, y + 21f, bannerSubPaint)
                y += 50f

                items.forEachIndexed { idx, entry ->
                    ensureSpace(46f)
                    val meta = buildString {
                        append("${idx + 1}. ${entry.subjectName} • ${entry.chapterTitle}")
                        if (entry.starMark.isNotBlank()) append(" • TM ${entry.starMark}")
                        append(" • ${entry.marks}M Format")
                    }
                    drawWrapped(meta, headingPaint, lineSpacing = 14f)
                    drawWrapped(entry.originalQuestion, questionPaint, lineSpacing = 15f)
                    y += 3f

                    if (entry.personalNotes.isNotBlank()) {
                        drawWrapped("Personal Notes: ${entry.personalNotes.trim()}", notePaint, indent = 8f, lineSpacing = 13.5f)
                        y += 3f
                    }

                    if (entry.level1Summary.isNotBlank()) {
                        drawWrapped("Quick Concept: ${entry.level1Summary.trim()}", bodyPaint, indent = 8f, lineSpacing = 13.5f)
                        y += 3f
                    }

                    entry.sections.forEach { section ->
                        ensureSpace(22f)
                        drawWrapped(section.heading, headingPaint.apply { textSize = 10f }, indent = 8f, lineSpacing = 13.5f)
                        headingPaint.textSize = 11.5f
                        if (section.summary.isNotBlank()) {
                            drawWrapped(section.summary.trim(), bodyPaint, indent = 14f, lineSpacing = 13f)
                        }
                        section.bulletPoints.forEach { bullet ->
                            drawWrapped("• ${bullet.trim()}", bodyPaint, indent = 18f, lineSpacing = 13f)
                        }
                        if (section.keyTerms.isNotEmpty()) {
                            drawWrapped(
                                "Underline in Exam: ${section.keyTerms.joinToString(", ")}",
                                subtitlePaint,
                                indent = 14f,
                                lineSpacing = 12.5f
                            )
                        }
                    }

                    if (entry.diagramTitles.isNotEmpty()) {
                        drawWrapped(
                            "Draw in Exam Diagrams: ${entry.diagramTitles.joinToString(" | ")}",
                            subtitlePaint,
                            indent = 8f,
                            lineSpacing = 13f
                        )
                    }

                    if (entry.vivaPearls.isNotEmpty()) {
                        drawWrapped(
                            "Viva Pearls: ${entry.vivaPearls.joinToString(" • ")}",
                            bodyPaint,
                            indent = 8f,
                            lineSpacing = 13f
                        )
                    }

                    y += 8f
                    ensureSpace(14f)
                    canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
                    y += 14f
                }

                drawFooter(canvas, pageNumber, subtitlePaint)
                document.finishPage(page)
                document.writeTo(outputStream)
                items.size
            } finally {
                document.close()
            }
        }
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int, paint: Paint) {
        canvas.drawText(
            "MED SIGN Official Revision Book • Page $pageNumber",
            MARGIN_X,
            PAGE_HEIGHT - 22f,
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
                    val candidate = "${current} ${words[i]}"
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
