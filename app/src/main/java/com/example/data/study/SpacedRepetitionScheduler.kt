package com.example.data.study

import com.example.data.local.FlashcardEntity
import com.example.domain.model.FlashcardRating
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object SpacedRepetitionScheduler {
    private const val ONE_MINUTE_MS = 60_000L
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    fun currentLocalEpochDay(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val offsetMs = cal.timeZone.getOffset(cal.timeInMillis)
        return TimeUnit.MILLISECONDS.toDays(cal.timeInMillis + offsetMs)
    }

    fun scheduleNext(
        card: FlashcardEntity,
        rating: FlashcardRating,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlashcardEntity {
        val (newReps, newIntervalDays, newEase, nextReviewAt, newDifficult) = when (rating) {
            FlashcardRating.AGAIN -> {
                val ease = (card.easeFactor - 0.2f).coerceAtLeast(1.3f)
                ScheduleOutcome(
                    repetitions = 0,
                    intervalDays = 0,
                    easeFactor = ease,
                    nextReviewAtEpochMs = nowEpochMs + 10 * ONE_MINUTE_MS,
                    isDifficult = true
                )
            }

            FlashcardRating.HARD -> {
                val reps = card.repetitions + 1
                val interval = if (card.intervalDays <= 0) {
                    1
                } else {
                    (card.intervalDays * 1.2f).roundToInt().coerceAtLeast(1)
                }
                val ease = (card.easeFactor - 0.15f).coerceAtLeast(1.3f)
                ScheduleOutcome(
                    repetitions = reps,
                    intervalDays = interval,
                    easeFactor = ease,
                    nextReviewAtEpochMs = nowEpochMs + interval * ONE_DAY_MS,
                    isDifficult = card.isDifficult
                )
            }

            FlashcardRating.GOOD -> {
                val reps = card.repetitions + 1
                val interval = when (card.repetitions) {
                    0 -> 1
                    1 -> 3
                    else -> (card.intervalDays * card.easeFactor).roundToInt().coerceAtLeast(2)
                }
                ScheduleOutcome(
                    repetitions = reps,
                    intervalDays = interval,
                    easeFactor = card.easeFactor,
                    nextReviewAtEpochMs = nowEpochMs + interval * ONE_DAY_MS,
                    isDifficult = false
                )
            }

            FlashcardRating.EASY -> {
                val reps = card.repetitions + 1
                val interval = when (card.repetitions) {
                    0 -> 4
                    1 -> 6
                    else -> (card.intervalDays * card.easeFactor * 1.3f).roundToInt().coerceAtLeast(3)
                }
                val ease = (card.easeFactor + 0.15f).coerceAtMost(3.0f)
                ScheduleOutcome(
                    repetitions = reps,
                    intervalDays = interval,
                    easeFactor = ease,
                    nextReviewAtEpochMs = nowEpochMs + interval * ONE_DAY_MS,
                    isDifficult = false
                )
            }
        }

        return card.copy(
            repetitions = newReps,
            intervalDays = newIntervalDays,
            easeFactor = newEase,
            nextReviewAtEpochMs = nextReviewAt,
            lastReviewedAtEpochMs = nowEpochMs,
            isDifficult = newDifficult
        )
    }

    private data class ScheduleOutcome(
        val repetitions: Int,
        val intervalDays: Int,
        val easeFactor: Float,
        val nextReviewAtEpochMs: Long,
        val isDifficult: Boolean
    )
}
