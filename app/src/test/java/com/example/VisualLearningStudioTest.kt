package com.example

import com.example.data.visualstudio.SvgDiagramSanitizer
import com.example.data.visualstudio.VisualStudioSeedLibrary
import com.example.domain.visualstudio.VisualFlowStep
import com.example.domain.visualstudio.VisualFlowchart
import com.example.domain.visualstudio.VisualSubjectTrack
import com.example.domain.visualstudio.VisualWorkflowStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualLearningStudioTest {

    @Test
    fun curatedThirdYearLibrary_coversEntOphthPsmFmt_withAllEightSectionsAndValidSvgs() {
        val packages = VisualStudioSeedLibrary.curatedThirdYearPackages()
        assertTrue("Expected at least 8 curated 3rd MBBS packages", packages.size >= 8)

        val subjectIds = packages.map { it.subjectId }.toSet()
        VisualSubjectTrack.entries.forEach { track ->
            assertTrue("Missing curated packages for ${track.fullTitle}", track.subjectId in subjectIds)
        }

        packages.forEach { pkg ->
            // 1. Easy Explanation
            assertTrue("Missing easy explanation summary for ${pkg.topicTitle}", pkg.easyExplanationSummary.isNotBlank())
            assertTrue("Missing key concepts for ${pkg.topicTitle}", pkg.keyConcepts.isNotEmpty())
            assertTrue("Missing difficult terms glossary for ${pkg.topicTitle}", pkg.difficultTerms.isNotEmpty())

            // 2. Visual Diagrams (valid sanitized SVG + clear labels + verified)
            assertTrue("Missing visual diagrams for ${pkg.topicTitle}", pkg.diagrams.isNotEmpty())
            pkg.diagrams.forEach { diag ->
                val result = SvgDiagramSanitizer.sanitizeAndValidate(diag.svgContent)
                assertTrue("Invalid curated SVG in ${pkg.topicTitle} (${diag.title}): ${result.issues}", result.isValid)
                assertTrue("Expected labels in ${diag.title}", diag.labels.isNotEmpty())
                assertTrue("Curated diagram must be verified: ${diag.title}", diag.isVerified && !diag.flaggedForReview)
            }

            // 3. Flowcharts (steps render into valid vector SVG)
            assertTrue("Missing flowcharts for ${pkg.topicTitle}", pkg.flowcharts.isNotEmpty())
            pkg.flowcharts.forEach { fc ->
                assertTrue("Flowchart must have steps in ${pkg.topicTitle}", fc.steps.size >= 3)
                val fcSvg = SvgDiagramSanitizer.buildFlowchartSvg(fc)
                val fcCheck = SvgDiagramSanitizer.sanitizeAndValidate(fcSvg)
                assertTrue("Generated flowchart SVG failed validation for ${fc.title}: ${fcCheck.issues}", fcCheck.isValid)
            }

            // 4. Classification / Comparison Tables
            assertTrue("Missing classification tables for ${pkg.topicTitle}", pkg.classificationTables.isNotEmpty())
            pkg.classificationTables.forEach { tbl ->
                assertTrue("Table headers empty in ${pkg.topicTitle}", tbl.headers.size >= 2)
                assertTrue("Table rows empty in ${pkg.topicTitle}", tbl.rows.size >= 2)
            }

            // 5. Memory Booster
            assertTrue("Missing mnemonics for ${pkg.topicTitle}", pkg.memoryBooster.mnemonics.isNotEmpty())
            assertTrue("Missing memory hooks for ${pkg.topicTitle}", pkg.memoryBooster.memoryHooks.isNotEmpty())
            assertTrue("Missing exam keywords for ${pkg.topicTitle}", pkg.memoryBooster.examKeywords.isNotEmpty())

            // 6. Clinical Connection
            assertTrue("Missing clinical summary for ${pkg.topicTitle}", pkg.clinicalSummary.isNotBlank())
            assertTrue("Missing clinical examples for ${pkg.topicTitle}", pkg.clinicalExamples.isNotEmpty())

            // 7. Exam Answers (2, 5, and 10 marks)
            assertTrue("Missing 2-mark answer for ${pkg.topicTitle}", pkg.examAnswers.twoMarkAnswer.isNotBlank())
            assertTrue("Missing 5-mark answer for ${pkg.topicTitle}", pkg.examAnswers.fiveMarkAnswer.isNotBlank())
            assertTrue("Missing 10-mark answer for ${pkg.topicTitle}", pkg.examAnswers.tenMarkAnswer.isNotBlank())

            // 8. Active Recall (flashcards + recall questions)
            assertTrue("Missing flashcards for ${pkg.topicTitle}", pkg.flashcards.size >= 2)
            assertTrue("Missing recall questions for ${pkg.topicTitle}", pkg.recallQuestions.isNotEmpty())

            // Governance
            assertEquals(VisualWorkflowStatus.APPROVED_PUBLISHED, pkg.workflowStatus)
            assertFalse("Curated package should have no unverified diagrams", pkg.hasUnverifiedDiagrams)
        }
    }

    @Test
    fun svgSanitizer_stripsScriptsEventHandlersAndExternalUrls_whilePreservingValidVectorGeometry() {
        val maliciousSvg = """
            ```svg
            <svg xmlns="http://www.w3.org/2000/svg" width="400" height="240" onload="alert(1)">
              <script>window.evil = true;</script>
              <foreignObject><div onclick="hack()">bad</div></foreignObject>
              <rect x="10" y="10" width="180" height="80" fill="#EFF6FF" stroke="#1E3A8A" onclick="steal()" />
              <circle cx="280" cy="50" r="30" fill="#CCFBF1" stroke="#0F766E" />
              <text x="24" y="55" font-size="14" fill="#0F172A">Pars tensa</text>
              <a href="javascript:alert(2)"><line x1="10" y1="120" x2="200" y2="120" stroke="#0F172A"/></a>
            </svg>
            ```
        """.trimIndent()

        val result = SvgDiagramSanitizer.sanitizeAndValidate(maliciousSvg)
        assertTrue("Expected sanitized SVG to remain valid: ${result.issues}", result.isValid)
        assertFalse("Script tag must be stripped", result.sanitizedSvg.contains("<script", ignoreCase = true))
        assertFalse("foreignObject must be stripped", result.sanitizedSvg.contains("foreignObject", ignoreCase = true))
        assertFalse("Event handlers must be stripped", result.sanitizedSvg.contains("onload=", ignoreCase = true))
        assertFalse("onclick must be stripped", result.sanitizedSvg.contains("onclick=", ignoreCase = true))
        assertFalse("javascript: URI must be stripped", result.sanitizedSvg.contains("javascript:", ignoreCase = true))
        assertTrue("viewBox must be synthesized when missing", result.sanitizedSvg.contains("viewBox=\"0 0 400 240\""))
        assertTrue("Valid label text must remain", result.sanitizedSvg.contains("Pars tensa"))
    }

    @Test
    fun svgSanitizer_rejectsEmptyOrNonSvgInput_andSupportsSafeAdminLabelEditing() {
        assertFalse(SvgDiagramSanitizer.sanitizeAndValidate("").isValid)
        assertFalse(SvgDiagramSanitizer.sanitizeAndValidate("<html><body>Not an SVG</body></html>").isValid)
        assertFalse(SvgDiagramSanitizer.sanitizeAndValidate("<svg viewBox='0 0 100 100'><text>Only one text</text></svg>").isValid)

        val original = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 140">
              <rect x="10" y="10" width="280" height="120" fill="#FFFFFF" stroke="#1E3A8A"/>
              <circle cx="80" cy="70" r="24" fill="#CCFBF1" stroke="#0F766E"/>
              <text x="120" y="75" font-size="14">Old Label</text>
            </svg>
        """.trimIndent()

        val updated = SvgDiagramSanitizer.replaceTextLabelsInSvg(original, mapOf("Old Label" to "Pars Flaccida (Shrapnell)"))
        assertTrue(updated.contains("Pars Flaccida (Shrapnell)"))
        assertFalse(updated.contains("Old Label"))
    }

    @Test
    fun flowchartSvgBuilder_generatesZoomableVectorSvgWithBranchLabels() {
        val flowchart = VisualFlowchart(
            id = "fc_test",
            title = "Acute Angle-Closure Glaucoma Management",
            subtitle = "Emergency IOP reduction pathway",
            steps = listOf(
                VisualFlowStep("s1", "Acute Painful Red Eye + Mid-Dilated Fixed Pupil", "IOP > 50 mmHg, hazy cornea", "Trigger"),
                VisualFlowStep("s2", "IV Mannitol + IV Acetazolamide + Topical Pilocarpine", "Lower IOP rapidly before laser", "First-Line", "Step 1"),
                VisualFlowStep("s3", "Cornea Clear & IOP Controlled?", "Assess gonioscopy", "Decision", "Re-check"),
                VisualFlowStep("s4", "Bilateral Nd:YAG Laser Peripheral Iridotomy", "Definitive prophylaxis for both eyes", "Definitive", "Definitive")
            )
        )

        val svg = SvgDiagramSanitizer.buildFlowchartSvg(flowchart)
        val validation = SvgDiagramSanitizer.sanitizeAndValidate(svg)
        assertTrue("Flowchart SVG should validate cleanly: ${validation.issues}", validation.isValid)
        assertTrue(validation.sanitizedSvg.contains("Nd:YAG Laser Peripheral Iridotomy"))
        val html = SvgDiagramSanitizer.buildSafeHtmlDocument(validation.sanitizedSvg, isDarkSurface = false, zoomPercent = 150)
        assertTrue(html.contains("<!doctype html>", ignoreCase = true))
        assertTrue(html.contains("width: 150%"))
    }
}
