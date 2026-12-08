package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.pdf.LargePdfPageExtractor
import com.example.domain.model.AiHandwritingEvaluation
import com.example.domain.model.HandwrittenPageItem
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream

@Serializable
private data class AiHandwritingFeedbackDto(
    val extractedText: String = "",
    val detectedConcepts: List<String> = emptyList(),
    val coveredPoints: List<String> = emptyList(),
    val missingPoints: List<String> = emptyList(),
    val factualErrors: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val suggestedIndicativeScore: Int = 0
)

class HandwrittenAiEvaluator(
    private val context: Context?
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val schema = Schema.obj(
        properties = mapOf(
            "extractedText" to Schema.string(description = "Clean transcription of handwritten text visible in the pages."),
            "detectedConcepts" to Schema.array(items = Schema.string()),
            "coveredPoints" to Schema.array(items = Schema.string()),
            "missingPoints" to Schema.array(items = Schema.string()),
            "factualErrors" to Schema.array(items = Schema.string()),
            "suggestions" to Schema.array(items = Schema.string()),
            "suggestedIndicativeScore" to Schema.integer(description = "Advisory practice percentage (0-100), never an official exam mark.")
        )
    )

    suspend fun evaluateHandwrittenAnswer(
        questionText: String,
        subjectName: String,
        maxMarks: Int,
        expectedKeyPointsSummary: String,
        pages: List<HandwrittenPageItem>
    ): Result<AiHandwritingEvaluation> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext Result.failure(
            IllegalStateException("Android context unavailable to analyze handwritten answer pages.")
        )
        if (pages.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Upload at least 1 handwritten page or PDF before requesting AI feedback.")
            )
        }

        try {
            val loadedImages = mutableListOf<Bitmap>()
            val loadedPdfs = mutableListOf<ByteArray>()

            for (page in pages.take(8)) {
                val uri = page.localUriString.takeIf { it.isNotBlank() }?.let { Uri.parse(it) } ?: continue
                if (page.mimeType == "application/pdf") {
                    val extracted = LargePdfPageExtractor.extractSelectedPages(appContext, uri, 1, 5)
                    if (extracted.isSuccess) {
                        loadedImages.addAll(extracted.getOrDefault(emptyList()))
                    } else {
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            val bytes = stream.readBytes()
                            if (bytes.isNotEmpty() && bytes.size <= 10 * 1024 * 1024) {
                                loadedPdfs.add(bytes)
                            }
                        }
                    }
                } else {
                    decodeScaledBitmap(appContext, uri)?.let { loadedImages.add(it) }
                }
            }

            if (loadedImages.isEmpty() && loadedPdfs.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("No readable local page images or PDFs were found on this device. Re-select pages to run AI handwriting analysis.")
                )
            }

            val prompt = buildString {
                appendLine("You are an Indian MBBS medical educator providing ADVISORY study feedback on a student's handwritten answer sheet.")
                appendLine("Subject: $subjectName | Question ($maxMarks Marks): $questionText")
                if (expectedKeyPointsSummary.isNotBlank()) {
                    appendLine("Expected Reference Answer Points:")
                    appendLine(expectedKeyPointsSummary.take(4000))
                }
                appendLine("Tasks:")
                appendLine("1. Transcribe readable handwritten points into extractedText (note illegible parts honestly).")
                appendLine("2. List medical concepts detected, important points covered, key missing exam points, and any factual errors.")
                appendLine("3. Give actionable answer presentation suggestions (diagrams, headings, keywords).")
                appendLine("4. Set suggestedIndicativeScore (0..100%) strictly as an advisory study metric; official marks remain solely with the human faculty evaluator.")
            }

            val input = content(role = "user") {
                loadedImages.forEach { bmp -> image(bmp) }
                loadedPdfs.forEach { pdf -> inlineData(pdf, "application/pdf") }
                text(prompt)
            }

            val rawJson = try {
                streamFeedback(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW, input = input)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Primary handwriting evaluator failed; trying gemini-3.1-flash-lite", e)
                try {
                    streamFeedback(modelName = "gemini-3.1-flash-lite", level = ThinkingLevel.MINIMAL, input = input)
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: Exception) {
                    Log.w(TAG, "Secondary handwriting evaluator failed; trying gemini-2.5-flash", e2)
                    streamFeedback(modelName = "gemini-2.5-flash", level = null, input = input)
                }
            } finally {
                loadedImages.forEach { if (!it.isRecycled) it.recycle() }
            }

            val dto = json.decodeFromString(AiHandwritingFeedbackDto.serializer(), rawJson)
            Result.success(
                AiHandwritingEvaluation(
                    isSuggestionOnly = true,
                    extractedText = dto.extractedText.trim().take(20_000),
                    detectedConcepts = dto.detectedConcepts.take(30),
                    coveredPoints = dto.coveredPoints.take(30),
                    missingPoints = dto.missingPoints.take(30),
                    factualErrors = dto.factualErrors.take(30),
                    suggestions = dto.suggestions.take(30),
                    suggestedIndicativeScore = dto.suggestedIndicativeScore.coerceIn(0, 100),
                    evaluatedAtEpochMs = System.currentTimeMillis(),
                    disclaimer = "AI Suggestion Only — Not an official mark. Human evaluator marks remain separate."
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Handwriting AI feedback failed", e)
            Result.failure(
                IllegalStateException(
                    enrichAppCheckErrorMessage(
                        e.localizedMessage ?: "Failed to evaluate handwritten answer via Firebase AI Logic."
                    )
                )
            )
        }
    }

    private suspend fun streamFeedback(
        modelName: String,
        level: ThinkingLevel?,
        input: com.google.firebase.ai.type.Content
    ): String {
        ensureAppCheckReadyForAi(context, forceRefresh = false)
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                if (level != null) {
                    thinkingConfig = thinkingConfig { thinkingLevel = level }
                }
            }
        )
        return withTimeout(60_000L) {
            val sb = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString()
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > 1400 || opts.outHeight / sample > 1400) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            // Normalize JPEG/PNG byte size if huge
            bmp?.let {
                val out = ByteArrayOutputStream()
                it.compress(Bitmap.CompressFormat.JPEG, 85, out)
                it
            }
        }.getOrNull()
    }

    private companion object {
        const val TAG = "HandwrittenAiEval"
    }
}
