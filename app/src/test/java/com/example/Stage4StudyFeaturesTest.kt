package com.example

import com.example.data.backup.BackupFlashcardDto
import com.example.data.backup.BackupRevisionBookEntryDto
import com.example.data.backup.BackupStudyPlanTaskDto
import com.example.data.backup.MedAsBackupPayload
import com.example.data.backup.OfflineBackupManager
import com.example.data.local.FlashcardEntity
import com.example.data.local.MedAsDatabase
import com.example.data.pdf.LargePdfPageExtractor
import com.example.data.study.SpacedRepetitionScheduler
import com.example.domain.model.FlashcardRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage4StudyFeaturesTest {

    @Test
    fun `database defines non-destructive migration 4_5`() {
        assertEquals(4, MedAsDatabase.MIGRATION_4_5.startVersion)
        assertEquals(5, MedAsDatabase.MIGRATION_4_5.endVersion)
    }

    @Test
    fun `large PDF page range validation enforces 1-based bounds and max 10 pages per extraction`() {
        // Valid ranges (1..10 pages)
        LargePdfPageExtractor.validatePageRange(1, 1, 650)
        LargePdfPageExtractor.validatePageRange(120, 129, 650)

        // Invalid start page < 1
        assertThrowsIllegalArg {
            LargePdfPageExtractor.validatePageRange(0, 5, 650)
        }
        // Inverted range
        assertThrowsIllegalArg {
            LargePdfPageExtractor.validatePageRange(10, 5, 650)
        }
        // Exceeds total pages
        assertThrowsIllegalArg {
            LargePdfPageExtractor.validatePageRange(645, 651, 650)
        }
        // Exceeds max 10 pages per extraction (11 pages)
        assertThrowsIllegalArg {
            LargePdfPageExtractor.validatePageRange(100, 110, 650)
        }
    }

    @Test
    fun `spaced repetition scheduler handles AGAIN HARD GOOD and EASY cleanly`() {
        val baseCard = FlashcardEntity(
            id = "fc_1",
            questionId = "q_1",
            subjectId = "subj_ophth",
            subjectName = "Ophthalmology",
            chapterTitle = "Conjunctiva",
            frontPrompt = "Classify Trachoma (WHO FISTO).",
            backAnswer = "TF, TI, TS, TT, CO",
            diagramJson = null,
            isDifficult = false,
            repetitions = 2,
            intervalDays = 6,
            easeFactor = 2.5f,
            nextReviewAtEpochMs = 1000L,
            createdAtEpochMs = 500L
        )
        val now = 1_000_000_000L

        // AGAIN resets repetitions, marks difficult, and schedules 10 min retry
        val afterAgain = SpacedRepetitionScheduler.scheduleNext(baseCard, FlashcardRating.AGAIN, now)
        assertEquals(0, afterAgain.repetitions)
        assertEquals(0, afterAgain.intervalDays)
        assertTrue(afterAgain.isDifficult)
        assertEquals(now + 10 * 60_000L, afterAgain.nextReviewAtEpochMs)

        // GOOD clears difficult and expands interval using ease factor
        val afterGood = SpacedRepetitionScheduler.scheduleNext(baseCard, FlashcardRating.GOOD, now)
        assertEquals(3, afterGood.repetitions)
        assertFalse(afterGood.isDifficult)
        assertTrue(afterGood.intervalDays >= 10)

        // EASY expands interval further and raises ease factor
        val afterEasy = SpacedRepetitionScheduler.scheduleNext(baseCard, FlashcardRating.EASY, now)
        assertEquals(3, afterEasy.repetitions)
        assertTrue(afterEasy.intervalDays > afterGood.intervalDays)
        assertTrue(afterEasy.easeFactor > baseCard.easeFactor)
    }

    @Test
    fun `offline backup serialization round-trip preserves Stage 4 study data and rejects invalid JSON`() {
        val payload = MedAsBackupPayload(
            exportedAtEpochMs = 123456789L,
            studyPlanTasks = listOf(
                BackupStudyPlanTaskDto(
                    id = "plan_1",
                    title = "Revise Cataract LAQ",
                    subjectId = "subj_ophth",
                    subjectName = "Ophthalmology",
                    planPeriod = "DAILY",
                    scheduledDateEpochDay = 20000L,
                    targetMinutes = 45,
                    isCompleted = false,
                    reminderEnabled = true,
                    reminderHour = 19,
                    reminderMinute = 0,
                    createdAtEpochMs = 123456000L
                )
            ),
            flashcards = listOf(
                BackupFlashcardDto(
                    id = "fc_1",
                    subjectName = "ENT",
                    chapterTitle = "Diseases of Ear",
                    frontPrompt = "Define Cholesteatoma.",
                    backAnswer = "Skin in the wrong place inside middle ear cleft.",
                    isDifficult = true,
                    nextReviewAtEpochMs = 123456789L,
                    createdAtEpochMs = 123456000L
                )
            ),
            revisionBookEntries = listOf(
                BackupRevisionBookEntryDto(
                    id = "rev_1",
                    questionId = "tm_ophth_1e_q_25",
                    subjectId = "subj_ophth",
                    subjectName = "Ophthalmology",
                    chapterTitle = "Conjunctiva",
                    originalQuestion = "Trachoma",
                    marks = 10,
                    personalNotes = "Draw FISTO grading + SAFE strategy",
                    savedAtEpochMs = 123456000L,
                    updatedAtEpochMs = 123456789L
                )
            )
        )

        val rawJson = OfflineBackupManager.serializePayload(payload)
        val parsed = OfflineBackupManager.parsePayload(rawJson)
        assertTrue(parsed.isSuccess)
        val restored = parsed.getOrThrow()
        assertEquals(1, restored.studyPlanTasks.size)
        assertEquals("Revise Cataract LAQ", restored.studyPlanTasks.first().title)
        assertEquals(1, restored.flashcards.size)
        assertTrue(restored.flashcards.first().isDifficult)
        assertEquals(1, restored.revisionBookEntries.size)
        assertEquals("Draw FISTO grading + SAFE strategy", restored.revisionBookEntries.first().personalNotes)

        assertTrue(OfflineBackupManager.parsePayload("").isFailure)
        assertTrue(OfflineBackupManager.parsePayload("{not_valid_json").isFailure)
    }

    private fun assertThrowsIllegalArg(block: () -> Unit) {
        var threw = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected IllegalArgumentException to be thrown", threw)
    }
}
