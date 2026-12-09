package com.example.data.visualstudio

import com.example.domain.visualstudio.VisualFlowchart

data class SvgValidationResult(
    val isValid: Boolean,
    val sanitizedSvg: String,
    val issues: List<String> = emptyList()
)

object SvgDiagramSanitizer {
    private val SVG_EXTRACT_REGEX = Regex("""<svg\b[\s\S]*?</svg>""", RegexOption.IGNORE_CASE)
    private val DANGEROUS_TAG_BLOCK_REGEX = Regex(
        """<(script|iframe|object|embed|foreignObject|audio|video|link|meta)\b[\s\S]*?</\1>""",
        RegexOption.IGNORE_CASE
    )
    private val DANGEROUS_SELF_CLOSING_REGEX = Regex(
        """<(script|iframe|object|embed|foreignObject|link|meta)\b[^>]*/>""",
        RegexOption.IGNORE_CASE
    )
    private val EVENT_HANDLER_REGEX = Regex("""\s+on[a-z]+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)""", RegexOption.IGNORE_CASE)
    private val JAVASCRIPT_URI_REGEX = Regex("""javascript\s*:""", RegexOption.IGNORE_CASE)
    private val EXTERNAL_HREF_REGEX = Regex(
        """\s+(?:xlink:)?href\s*=\s*("https?://[^"]*"|'https?://[^']*')""",
        RegexOption.IGNORE_CASE
    )
    private val VIEWBOX_REGEX = Regex("""viewBox\s*=\s*["'][^"']+["']""", RegexOption.IGNORE_CASE)
    private val WIDTH_ATTR_REGEX = Regex("""\bwidth\s*=\s*["'](\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val HEIGHT_ATTR_REGEX = Regex("""\bheight\s*=\s*["'](\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val PRIMITIVE_REGEX = Regex(
        """<(path|rect|circle|ellipse|line|polygon|polyline|text)\b""",
        RegexOption.IGNORE_CASE
    )

    fun sanitizeAndValidate(rawSvg: String): SvgValidationResult {
        val issues = mutableListOf<String>()
        val trimmed = rawSvg.trim()
        if (trimmed.isBlank()) {
            return SvgValidationResult(false, "", listOf("SVG content is empty."))
        }

        val extracted = SVG_EXTRACT_REGEX.find(trimmed)?.value
        if (extracted == null) {
            return SvgValidationResult(false, "", listOf("Missing valid <svg>...</svg> root container."))
        }

        var clean = extracted
            .replace(DANGEROUS_TAG_BLOCK_REGEX, "")
            .replace(DANGEROUS_SELF_CLOSING_REGEX, "")
            .replace(EVENT_HANDLER_REGEX, "")
            .replace(EXTERNAL_HREF_REGEX, "")

        if (JAVASCRIPT_URI_REGEX.containsMatchIn(clean)) {
            clean = clean.replace(JAVASCRIPT_URI_REGEX, "")
            issues.add("Stripped disallowed script URI.")
        }

        // Ensure xmlns and viewBox are present for responsive mobile scaling
        val openTagEnd = clean.indexOf('>')
        if (openTagEnd <= 0) {
            return SvgValidationResult(false, "", listOf("Malformed opening <svg> tag."))
        }
        var openTag = clean.substring(0, openTagEnd + 1)
        if (!openTag.contains("xmlns=", ignoreCase = true)) {
            openTag = openTag.replaceFirst("<svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"", ignoreCase = true)
        }
        if (!VIEWBOX_REGEX.containsMatchIn(openTag)) {
            val w = WIDTH_ATTR_REGEX.find(openTag)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toInt() ?: 640
            val h = HEIGHT_ATTR_REGEX.find(openTag)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toInt() ?: 380
            openTag = openTag.replaceFirst(">", " viewBox=\"0 0 $w $h\">")
        }
        clean = openTag + clean.substring(openTagEnd + 1)

        val primitiveCount = PRIMITIVE_REGEX.findAll(clean).count()
        if (primitiveCount < 2) {
            issues.add("Diagram has fewer than 2 vector primitives and may be incomplete.")
            return SvgValidationResult(false, clean, issues)
        }

        return SvgValidationResult(isValid = true, sanitizedSvg = clean, issues = issues)
    }

    fun buildSafeHtmlDocument(
        sanitizedSvg: String,
        isDarkSurface: Boolean,
        zoomPercent: Int = 100
    ): String {
        val bg = if (isDarkSurface) "#171B22" else "#FFFFFE"
        val ink = if (isDarkSurface) "#E8ECF2" else "#171A21"
        val safeZoom = zoomPercent.coerceIn(75, 350)
        return """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes" />
              <style>
                * { box-sizing: border-box; }
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  height: 100%;
                  background: $bg;
                  color: $ink;
                  font-family: -apple-system, Roboto, "Helvetica Neue", Arial, sans-serif;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  overflow: auto;
                }
                .canvas-wrap {
                  width: $safeZoom%;
                  min-width: 100%;
                  padding: 8px;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                }
                svg {
                  width: 100%;
                  height: auto;
                  max-height: 100%;
                  display: block;
                  shape-rendering: geometricPrecision;
                  text-rendering: geometricPrecision;
                }
              </style>
            </head>
            <body>
              <div class="canvas-wrap">$sanitizedSvg</div>
            </body>
            </html>
        """.trimIndent()
    }

    fun replaceTextLabelsInSvg(svg: String, replacements: Map<String, String>): String {
        if (svg.isBlank() || replacements.isEmpty()) return svg
        var updated = svg
        replacements.forEach { (oldText, newText) ->
            val oldClean = oldText.trim()
            val newClean = escapeXml(newText.trim())
            if (oldClean.isNotBlank() && newClean.isNotBlank() && oldClean != newText.trim()) {
                updated = updated.replace(">${escapeXml(oldClean)}<", ">$newClean<")
                updated = updated.replace(">$oldClean<", ">$newClean<")
            }
        }
        return updated
    }

    /**
     * Deterministically converts a structured VisualFlowchart into a crisp, zero-overlap
     * vector SVG diagram with numbered stages, semantic accent colors, and downward arrows.
     */
    fun buildFlowchartSvg(flowchart: VisualFlowchart): String {
        val steps = flowchart.steps
        if (steps.isEmpty()) return ""

        val width = 620
        val cardWidth = 540
        val cardX = (width - cardWidth) / 2
        val headerHeight = 52
        val arrowGap = 28

        // Precompute wrapped lines and height for each step box
        data class LayoutBox(
            val y: Int,
            val height: Int,
            val titleLines: List<String>,
            val detailLines: List<String>,
            val badge: String,
            val branchLabel: String,
            val stepNumber: Int
        )

        val boxes = mutableListOf<LayoutBox>()
        var cursorY = headerHeight + 12

        steps.forEachIndexed { idx, step ->
            val titleLines = wrapText(step.title.ifBlank { "Step ${idx + 1}" }, 46).take(2)
            val detailLines = wrapText(step.detail, 64).take(3)
            val boxHeight = 22 + (titleLines.size * 20) + (detailLines.size * 17) + (if (step.badge.isNotBlank()) 12 else 4)
            boxes.add(
                LayoutBox(
                    y = cursorY,
                    height = boxHeight,
                    titleLines = titleLines,
                    detailLines = detailLines,
                    badge = step.badge.trim(),
                    branchLabel = step.branchLabel.trim(),
                    stepNumber = idx + 1
                )
            )
            cursorY += boxHeight + arrowGap
        }

        val totalHeight = (cursorY + 10).coerceAtLeast(180)
        return buildString {
            append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $width $totalHeight">""")
            append("""<defs><marker id="flowArrow" viewBox="0 0 10 10" refX="5" refY="8" markerWidth="7" markerHeight="7" orient="auto"><path d="M1,1 L5,9 L9,1 z" fill="#1B365D"/></marker></defs>""")
            append("""<rect x="0" y="0" width="$width" height="$totalHeight" rx="14" fill="#FAF9F6"/>""")
            // Title Header
            append("""<rect x="$cardX" y="10" width="$cardWidth" height="36" rx="10" fill="#1B365D"/>""")
            append("""<text x="${width / 2}" y="33" text-anchor="middle" font-size="14" font-weight="700" fill="#FFFFFF">${escapeXml(flowchart.title.take(58))}</text>""")

            boxes.forEachIndexed { index, box ->
                val accent = stepAccentColor(box.badge, index)
                val fillTint = stepTintColor(box.badge, index)
                // Card container
                append("""<rect x="$cardX" y="${box.y}" width="$cardWidth" height="${box.height}" rx="12" fill="$fillTint" stroke="$accent" stroke-width="1.6"/>""")
                // Left step number pill
                append("""<circle cx="${cardX + 24}" cy="${box.y + 24}" r="13" fill="$accent"/>""")
                append("""<text x="${cardX + 24}" y="${box.y + 29}" text-anchor="middle" font-size="12" font-weight="700" fill="#FFFFFF">${box.stepNumber}</text>""")

                // Optional top-right badge
                if (box.badge.isNotBlank()) {
                    val bText = box.badge.take(18)
                    val bWidth = (bText.length * 7 + 16).coerceAtLeast(62)
                    val bX = cardX + cardWidth - bWidth - 12
                    append("""<rect x="$bX" y="${box.y + 10}" width="$bWidth" height="20" rx="6" fill="$accent" fill-opacity="0.14"/>""")
                    append("""<text x="${bX + bWidth / 2}" y="${box.y + 24}" text-anchor="middle" font-size="10.5" font-weight="700" fill="$accent">${escapeXml(bText)}</text>""")
                }

                // Title lines
                var textY = box.y + 27
                box.titleLines.forEach { tLine ->
                    append("""<text x="${cardX + 48}" y="$textY" font-size="13.5" font-weight="700" fill="#171A21">${escapeXml(tLine)}</text>""")
                    textY += 20
                }
                // Detail lines
                box.detailLines.forEach { dLine ->
                    append("""<text x="${cardX + 48}" y="$textY" font-size="11.8" font-weight="400" fill="#464E5D">${escapeXml(dLine)}</text>""")
                    textY += 17
                }

                // Downward connector arrow to next step
                if (index < boxes.lastIndex) {
                    val y1 = box.y + box.height + 2
                    val y2 = boxes[index + 1].y - 4
                    val midX = width / 2
                    append("""<line x1="$midX" y1="$y1" x2="$midX" y2="$y2" stroke="#1B365D" stroke-width="2" marker-end="url(#flowArrow)"/>""")
                    if (box.branchLabel.isNotBlank()) {
                        append("""<text x="${midX + 10}" y="${(y1 + y2) / 2 + 4}" font-size="10.5" font-weight="600" fill="#1D6A5B">${escapeXml(box.branchLabel.take(36))}</text>""")
                    }
                }
            }
            append("</svg>")
        }
    }

    private fun stepAccentColor(badge: String, index: Int): String {
        val lower = badge.lowercase()
        return when {
            "red flag" in lower || "emergency" in lower || "danger" in lower || "complication" in lower -> "#9F2B2B"
            "manage" in lower || "treat" in lower || "first-line" in lower || "drug" in lower -> "#1D6A5B"
            "investigat" in lower || "diagnos" in lower || "criteria" in lower -> "#9A6623"
            index % 3 == 0 -> "#1B365D"
            index % 3 == 1 -> "#1D6A5B"
            else -> "#9A6623"
        }
    }

    private fun stepTintColor(badge: String, index: Int): String {
        val lower = badge.lowercase()
        return when {
            "red flag" in lower || "emergency" in lower || "danger" in lower || "complication" in lower -> "#FCF4F4"
            "manage" in lower || "treat" in lower || "first-line" in lower || "drug" in lower -> "#F2FAF7"
            "investigat" in lower || "diagnos" in lower || "criteria" in lower -> "#FDF8EE"
            index % 2 == 0 -> "#FFFFFF"
            else -> "#F6F8FB"
        }
    }

    private fun wrapText(text: String, maxCharsPerLine: Int): List<String> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isBlank()) return emptyList()
        val words = clean.split(" ")
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        for (word in words) {
            if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= maxCharsPerLine) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current.clear()
                current.append(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
