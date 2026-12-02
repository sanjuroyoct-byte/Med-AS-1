package com.example.data.ai

import android.util.Log
import com.example.domain.model.PracticalVivaStation
import com.example.domain.model.VivaQuestionItem
import com.example.domain.model.VivaStationCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

private const val VIVA_TAG = "PracticalVivaAiGen"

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

        return try {
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-3.8-flash",
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = vivaSchema
                    temperature = 0.25f
                }
            )
            val response = withTimeout(45_000L) {
                model.generateContent(prompt)
            }
            val raw = response.text?.trim()
                ?: return Result.failure(IllegalStateException("AI returned an empty Viva station."))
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
            Result.failure(IllegalStateException(t.message ?: "Unable to generate Viva station right now."))
        }
    }
}
