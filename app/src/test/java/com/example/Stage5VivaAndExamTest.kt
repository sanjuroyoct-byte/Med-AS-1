package com.example

import com.example.data.ai.PracticalVivaAiGenerator
import com.example.data.backup.BackupTimedExamAttemptDto
import com.example.data.backup.BackupVivaStationDto
import com.example.data.backup.MedAsBackupPayload
import com.example.data.backup.OfflineBackupManager
import com.example.data.local.MedAsDatabase
import com.example.data.notifications.StudyReminderScheduler
import com.example.data.viva.PracticalVivaSeeder
import com.example.domain.model.MockExamPreset
import com.example.domain.model.VivaStationCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Stage5VivaAndExamTest {

    @Test
    fun `Room MIGRATION_5_6 has expected start and end versions`() {
        assertEquals(5, MedAsDatabase.MIGRATION_5_6.startVersion)
        assertEquals(6, MedAsDatabase.MIGRATION_5_6.endVersion)
    }

    @Test
    fun `bundled Viva OSCE stations cover all four Third MBBS subjects with clues and examiner questions`() {
        val stations = PracticalVivaSeeder.bundledStations(nowMs = 1_700_000_000_000L)
        assertTrue(stations.size >= 8)

        val subjectIds = stations.map { it.subjectId }.toSet()
        assertTrue(subjectIds.contains("subj_ent"))
        assertTrue(subjectIds.contains("subj_ophth"))
        assertTrue(subjectIds.contains("subj_fmt_y3"))
        assertTrue(subjectIds.contains("subj_psm"))

        assertTrue(stations.all { it.title.isNotBlank() && it.scenarioSummary.isNotBlank() })
        assertTrue(stations.all { it.identificationCluesJson.length > 5 && it.questionsJson.length > 10 })
        assertTrue(stations.count { !it.diagramJson.isNullOrBlank() } >= 4)
    }

    @Test
    fun `StudyReminderScheduler schedules strictly into the future and rolls over past times to next day`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.MARCH)
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 20)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis

        // Target 21:00 -> same day 30 mins later
        val laterToday = StudyReminderScheduler.computeTriggerTimeMillis(hour = 21, minute = 0, nowMs = nowMs)
        assertEquals(30L * 60_000L, laterToday - nowMs)

        // Target 19:00 -> already passed, rolls over to next day (22.5 hours later)
        val tomorrow = StudyReminderScheduler.computeTriggerTimeMillis(hour = 19, minute = 0, nowMs = nowMs)
        assertTrue(tomorrow > nowMs)
        assertEquals(22L * 3_600_000L + 30L * 60_000L, tomorrow - nowMs)
    }

    @Test
    fun `PracticalVivaAiGenerator validates empty topic offline before calling Firebase AI`() = runBlocking {
        val generator = PracticalVivaAiGenerator()
        val result = generator.generateVivaStation(
            subjectId = "subj_ent",
            subjectName = "ENT",
            category = VivaStationCategory.INSTRUMENTS_SPOTTERS,
            topicOrInstrument = " "
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `MockExamPreset defines expected LAQ and SAQ counts and duration`() {
        assertEquals(0, MockExamPreset.QUICK_SAQ_DRILL.laqCount)
        assertEquals(4, MockExamPreset.QUICK_SAQ_DRILL.saqCount)
        assertEquals(1, MockExamPreset.ASRAM_MINI_PAPER.laqCount)
        assertEquals(2, MockExamPreset.ASRAM_MINI_PAPER.saqCount)
        assertTrue(MockExamPreset.HIGH_YIELD_GAUNTLET.highYieldOnly)
    }

    @Test
    fun `offline backup v2 round-trip preserves Stage 5 Viva mastery and Timed Mock Exam attempts`() {
        val payload = MedAsBackupPayload(
            exportedAtEpochMs = 1_700_000_000_000L,
            vivaStations = listOf(
                BackupVivaStationDto(
                    id = "viva_ai_custom_1",
                    subjectId = "subj_ent",
                    subjectName = "ENT",
                    category = VivaStationCategory.INSTRUMENTS_SPOTTERS.name,
                    title = "Killian's Nasal Speculum",
                    scenarioSummary = "Anterior rhinoscopy instrument",
                    identificationCluesJson = "[\"Self-retaining blades\"]",
                    questionsJson = "[]",
                    isMastered = true,
                    isCustomOrAi = true,
                    createdAtEpochMs = 1_700_000_000_000L
                )
            ),
            timedExamAttempts = listOf(
                BackupTimedExamAttemptDto(
                    id = "mock_1",
                    title = "ASRAM Mini-Paper — ENT",
                    subjectId = "subj_ent",
                    subjectName = "ENT",
                    totalMarks = 20,
                    durationMinutes = 45,
                    scoredMarks = 16,
                    completedAtEpochMs = 1_700_000_000_000L,
                    itemsJson = "[]"
                )
            )
        )
        val raw = OfflineBackupManager.serializePayload(payload)
        val restored = OfflineBackupManager.parsePayload(raw).getOrThrow()
        assertEquals(2, restored.schemaVersion)
        assertEquals(1, restored.vivaStations.size)
        assertTrue(restored.vivaStations.first().isMastered)
        assertEquals(1, restored.timedExamAttempts.size)
        assertEquals(16, restored.timedExamAttempts.first().scoredMarks)
    }
}
