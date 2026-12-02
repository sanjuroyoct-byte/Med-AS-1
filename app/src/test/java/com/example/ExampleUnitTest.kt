package com.example

import com.example.data.local.MedAsSeedData
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.StudentPreferences
import com.example.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `seed data defines all four MBBS academic years with Third MBBS TM priority`() {
        val years = MedAsSeedData.academicYears
        assertEquals(4, years.size)
        assertEquals(listOf("year_1", "year_2", "year_3", "year_4"), years.map { it.id })

        val thirdYear = years.first { it.id == "year_3" }
        assertTrue(thirdYear.isTmPrioritized)
        assertFalse(years.first { it.id == "year_1" }.isTmPrioritized)
    }

    @Test
    fun `seed data covers required Third MBBS TM subjects without inventing questions`() {
        val thirdYearSubjects = MedAsSeedData.subjects.filter { it.yearId == "year_3" }
        assertEquals(4, thirdYearSubjects.size)
        assertTrue(thirdYearSubjects.all { it.isTmSupported })

        val codes = thirdYearSubjects.map { it.shortCode }.toSet()
        assertEquals(setOf("PSM", "ENT", "OPHT", "FMT"), codes)
    }

    @Test
    fun `exam marks and explanation levels match Med AS specification`() {
        assertEquals(listOf(2, 3, 5, 10, 15), ExamMarksOption.entries.map { it.marks })
        assertEquals(listOf(1, 2, 3), ExplanationLevel.entries.map { it.level })
    }

    @Test
    fun `default student preferences start un-onboarded with Third MBBS active`() {
        val defaults = StudentPreferences()
        assertFalse(defaults.onboardingCompleted)
        assertEquals("year_3", defaults.activeYearId)
        assertEquals(ExamMarksOption.FIVE, defaults.defaultMarks)
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
    }
}
