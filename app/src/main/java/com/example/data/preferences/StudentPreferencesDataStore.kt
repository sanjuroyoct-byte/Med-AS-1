package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.StudentPreferences
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.studentPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "med_as_student_preferences"
)

class StudentPreferencesDataStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val STUDENT_NAME = stringPreferencesKey("student_name")
        val UNIVERSITY_NAME = stringPreferencesKey("university_name")
        val ACTIVE_YEAR_ID = stringPreferencesKey("active_year_id")
        val DAILY_TARGET_HOURS = intPreferencesKey("daily_target_hours")
        val DEFAULT_MARKS = intPreferencesKey("default_marks")
        val PREFERRED_LEVEL = intPreferencesKey("preferred_level")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val EXAM_COUNTDOWN_LABEL = stringPreferencesKey("exam_countdown_label")
    }

    val preferencesFlow: Flow<StudentPreferences> = context.studentPrefsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val marksVal = prefs[Keys.DEFAULT_MARKS] ?: ExamMarksOption.FIVE.marks
            val levelVal = prefs[Keys.PREFERRED_LEVEL] ?: ExplanationLevel.LEARN.level
            val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name

            StudentPreferences(
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                studentName = prefs[Keys.STUDENT_NAME] ?: "",
                universityName = prefs[Keys.UNIVERSITY_NAME] ?: "",
                activeYearId = prefs[Keys.ACTIVE_YEAR_ID] ?: "year_3",
                dailyTargetHours = (prefs[Keys.DAILY_TARGET_HOURS] ?: 4).coerceIn(1, 16),
                defaultMarks = ExamMarksOption.entries.firstOrNull { it.marks == marksVal }
                    ?: ExamMarksOption.FIVE,
                preferredLevel = ExplanationLevel.entries.firstOrNull { it.level == levelVal }
                    ?: ExplanationLevel.LEARN,
                themeMode = ThemeMode.entries.firstOrNull { it.name == themeName }
                    ?: ThemeMode.SYSTEM,
                examCountdownLabel = prefs[Keys.EXAM_COUNTDOWN_LABEL] ?: ""
            )
        }

    suspend fun completeOnboarding(
        studentName: String,
        universityName: String,
        activeYearId: String,
        dailyTargetHours: Int,
        defaultMarks: ExamMarksOption,
        themeMode: ThemeMode
    ) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = true
            prefs[Keys.STUDENT_NAME] = studentName.trim()
            prefs[Keys.UNIVERSITY_NAME] = universityName.trim()
            prefs[Keys.ACTIVE_YEAR_ID] = activeYearId
            prefs[Keys.DAILY_TARGET_HOURS] = dailyTargetHours.coerceIn(1, 16)
            prefs[Keys.DEFAULT_MARKS] = defaultMarks.marks
            prefs[Keys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun updateProfile(studentName: String, universityName: String, examLabel: String) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.STUDENT_NAME] = studentName.trim()
            prefs[Keys.UNIVERSITY_NAME] = universityName.trim()
            prefs[Keys.EXAM_COUNTDOWN_LABEL] = examLabel.trim()
        }
    }

    suspend fun updateActiveYear(yearId: String) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_YEAR_ID] = yearId
        }
    }

    suspend fun updateDailyTargetHours(hours: Int) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.DAILY_TARGET_HOURS] = hours.coerceIn(1, 16)
        }
    }

    suspend fun updateDefaultMarks(marksOption: ExamMarksOption) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_MARKS] = marksOption.marks
        }
    }

    suspend fun updatePreferredLevel(level: ExplanationLevel) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_LEVEL] = level.level
        }
    }

    suspend fun updateThemeMode(themeMode: ThemeMode) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun restoreFromCloud(
        studentName: String,
        universityName: String,
        activeYearId: String,
        dailyTargetHours: Int,
        defaultMarks: Int,
        preferredLevel: Int,
        themeMode: String,
        examCountdownLabel: String,
        onboardingCompleted: Boolean
    ) {
        context.studentPrefsDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = onboardingCompleted
            prefs[Keys.STUDENT_NAME] = studentName.trim()
            prefs[Keys.UNIVERSITY_NAME] = universityName.trim()
            prefs[Keys.ACTIVE_YEAR_ID] = activeYearId
            prefs[Keys.DAILY_TARGET_HOURS] = dailyTargetHours.coerceIn(1, 16)
            prefs[Keys.DEFAULT_MARKS] = defaultMarks
            prefs[Keys.PREFERRED_LEVEL] = preferredLevel.coerceIn(1, 3)
            prefs[Keys.THEME_MODE] = ThemeMode.entries.firstOrNull { it.name == themeMode }?.name
                ?: ThemeMode.SYSTEM.name
            prefs[Keys.EXAM_COUNTDOWN_LABEL] = examCountdownLabel.trim()
        }
    }
}
