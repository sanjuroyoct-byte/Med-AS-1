package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentName: String = "",
    val universityName: String? = null,
    val activeYearId: String = "year_3",
    val dailyTargetHours: Long = 4L,
    val defaultMarks: Long = 5L,
    val preferredLevel: Long = 2L,
    val themeMode: String = "LIGHT",
    val examCountdownLabel: String? = null,
    val onboardingCompleted: Boolean = false,
    val lastSyncedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudStudyTask(
    @DocumentId val id: String = "",
    val title: String = "",
    val subjectId: String? = null,
    val subjectName: String = "",
    val questionId: String? = null,
    val planPeriod: String = "DAILY",
    val scheduledDateEpochDay: Long = 0L,
    val targetMinutes: Long = 30L,
    val completed: Boolean = false,
    val reminderEnabled: Boolean = false,
    val reminderHour: Long = 19L,
    val reminderMinute: Long = 0L,
    val notes: String = "",
    val clientCreatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudFlashcard(
    @DocumentId val id: String = "",
    val questionId: String? = null,
    val subjectId: String? = null,
    val subjectName: String = "",
    val chapterTitle: String = "",
    val frontPrompt: String = "",
    val backAnswer: String = "",
    val difficult: Boolean = false,
    val repetitions: Long = 0L,
    val intervalDays: Long = 0L,
    val easeFactor: Double = 2.5,
    val nextReviewAtEpochMs: Long = 0L,
    val lastReviewedAtEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudRevisionEntry(
    @DocumentId val id: String = "",
    val questionId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val chapterTitle: String = "",
    val originalQuestion: String = "",
    val marks: Long = 5L,
    val personalNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudQuestionState(
    @DocumentId val id: String = "",
    val questionId: String = "",
    val answerStatus: String = "PENDING",
    val bookmarked: Boolean = false,
    val asramFirstInternal: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudExamAttempt(
    @DocumentId val id: String = "",
    val title: String = "",
    val subjectId: String? = null,
    val subjectName: String = "",
    val totalMarks: Long = 50L,
    val durationMinutes: Long = 60L,
    val scoredMarks: Long = 0L,
    val questionCount: Long = 1L,
    val completedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudNeetPgMockAttempt(
    @DocumentId val id: String = "",
    val modeTitle: String = "",
    val subjectFilter: String = "",
    val totalQuestions: Long = 0L,
    val correctCount: Long = 0L,
    val wrongCount: Long = 0L,
    val skippedCount: Long = 0L,
    val scoreMarks: Long = 0L,
    val maxMarks: Long = 0L,
    val durationMinutes: Long = 15L,
    val completedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudStudySessionLog(
    @DocumentId val id: String = "",
    val moduleType: String = "",
    val subjectName: String = "",
    val durationMinutes: Long = 0L,
    val loggedDateEpochDay: Long = 0L,
    val clientCreatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CloudSyncSummary(
    val isSyncing: Boolean = false,
    val uploadedCount: Int = 0,
    val pulledCount: Int = 0,
    val lastSyncEpochMs: Long? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)
