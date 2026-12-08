package com.example.data.ai

import android.util.Log
import com.example.domain.model.PracticalVivaStation
import com.example.domain.model.VivaQuestionItem
import com.example.domain.model.VivaStationCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

private const val VIVA_TAG = "PracticalVivaAiGen"
private const val VIVA_PRIMARY_TIMEOUT_MS = 25_000L
private const val VIVA_FALLBACK_TIMEOUT_MS = 35_000L
private val VIVA_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val VIVA_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val VIVA_TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

@Serializable
private data class GeneratedVivaStationDto(
    val title: String,
    val scenarioSummary: String,
    val identificationClues: List<String> = emptyList(),
    val questions: List<VivaQuestionItem> = emptyList()
)

class PracticalVivaAiGenerator {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val vivaSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise medical OSCE / Practical / Viva station title."),
            "scenarioSummary" to Schema.string(description = "Clinical presentation, specimen/instrument context, or spotter setup."),
            "identificationClues" to Schema.array(
                items = Schema.string(),
                description = "3–4 high-yield identification features or bedside examination landmarks."
            ),
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "prompt" to Schema.string(description = "Examiner viva question asked during MBBS university practical."),
                        "modelAnswer" to Schema.string(description = "Crisp, medically accurate answer expected by external examiners."),
                        "examinerTrap" to Schema.string(description = "Common student mistake or examiner follow-up trap to avoid."),
                        "marksOrWeight" to Schema.string(description = "e.g., 'Spotter Q1', 'Table Viva', or 'Clinical Case'.")
                    ),
                    optionalProperties = listOf("examinerTrap", "marksOrWeight")
                )
            )
        )
    )

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = vivaSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.1-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || VIVA_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return VIVA_TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                VIVA_TRANSIENT_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    suspend fun generateVivaStation(
        subjectId: String,
        subjectName: String,
        category: VivaStationCategory,
        topicOrInstrument: String
    ): Result<PracticalVivaStation> {
        val cleanTopic = topicOrInstrument.trim()
        if (cleanTopic.length < 2) {
            return Result.failure(IllegalArgumentException("Enter a topic, instrument, or case name."))
        }

        val prompt = """
You are an experienced Indian MBBS University External Practical Examiner preparing a realistic ${category.label} station.

Subject: $subjectName
Category: ${category.label}
Topic / Instrument / Case: "$cleanTopic"

Generate a crisp, authentic MBBS practical/viva drill with:
1. Accurate station title & clinical/spotter scenario.
2. 3–4 concrete identification clues (landmarks, instrument features, key findings, or chart parameters).
3. 3 high-yield Viva Voce questions asked by examiners, each with an exact model answer and a classic examiner trap warning.
Keep language direct, practical, and exam-ready.
        """.trimIndent()

        suspend fun streamJson(model: GenerativeModel): String {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            return buffer.toString().trim()
        }

        return try {
            val raw = try {
                withTimeout(VIVA_PRIMARY_TIMEOUT_MS) { streamJson(primaryModel) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(VIVA_TAG, "Primary Viva model timed out; failing over to gemini-3.1-flash-lite", e)
                withTimeout(VIVA_FALLBACK_TIMEOUT_MS) { streamJson(fallbackModel) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientFailure(e)) throw e
                Log.w(VIVA_TAG, "Primary Viva model hit transient failure; failing over to gemini-3.1-flash-lite", e)
                withTimeout(VIVA_FALLBACK_TIMEOUT_MS) { streamJson(fallbackModel) }
            }

            if (raw.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty Viva station."))
            }
            val dto = json.decodeFromString(GeneratedVivaStationDto.serializer(), raw)
            if (dto.questions.isEmpty()) {
                return Result.failure(IllegalStateException("AI response contained no Viva questions."))
            }
            Result.success(
                PracticalVivaStation(
                    id = "viva_ai_${UUID.randomUUID().toString().take(8)}",
                    subjectId = subjectId,
                    subjectName = subjectName,
                    category = category,
                    title = dto.title.ifBlank { cleanTopic },
                    scenarioSummary = dto.scenarioSummary,
                    identificationClues = dto.identificationClues,
                    questions = dto.questions,
                    linkedDiagram = null,
                    isMastered = false,
                    isCustomOrAi = true,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            )
        } catch (t: TimeoutCancellationException) {
            Log.e(VIVA_TAG, "Viva generation timed out", t)
            Result.failure(IllegalStateException("Viva station generation timed out. Check internet and retry."))
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.e(VIVA_TAG, "Viva generation failed", t)
            Result.failure(
                IllegalStateException(
                    enrichAppCheckErrorMessage(t.message ?: "Unable to generate Viva station right now.")
                )
            )
        }
    }
}
