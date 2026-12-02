package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MedAsDatabase
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: MedAsDatabase
    private lateinit var repository: SyllabusRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            MedAsDatabase.seedInitialSyllabus(database.medAsDao())
        }
        repository = SyllabusRepository(
            context = context,
            dao = database.medAsDao(),
            preferencesStore = StudentPreferencesDataStore(context)
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `app name matches Med AS branding`() {
        assertEquals("Med AS", context.getString(R.string.app_name))
    }

    @Test
    fun `seeded syllabus contains all four MBBS years and Third MBBS TM tracks`() = runBlocking {
        val years = repository.academicYears.first()
        assertEquals(4, years.size)
        assertTrue(years.any { it.id == "year_3" && it.isTmPrioritized })

        val thirdYearSubjects = repository.observeSubjectsByYear("year_3").first()
        assertEquals(4, thirdYearSubjects.size)
        assertTrue(thirdYearSubjects.all { it.isTmSupported })
    }

    @Test
    fun `adding chapters and topics persists and prevents duplicates`() = runBlocking {
        val addFirst = repository.addChapter("subj_ent", "Anatomy of Ear")
        assertTrue(addFirst.isSuccess)

        val addDup = repository.addChapter("subj_ent", "  anatomy of ear ")
        assertTrue(addDup.isFailure)

        val chapters = repository.observeChaptersBySubject("subj_ent").first()
        assertEquals(1, chapters.size)

        val addTopic = repository.addTopic(chapters.first().id, "Tympanic Membrane", true)
        assertTrue(addTopic.isSuccess)

        val topics = repository.observeTopicsByChapter(chapters.first().id).first()
        assertEquals(1, topics.size)
        assertTrue(topics.first().isHighYieldFocus)
    }

    @Test
    fun `onboarding preferences persist in DataStore`() = runBlocking {
        repository.completeOnboarding(
            studentName = "Dr. Ananya",
            universityName = "MUHS",
            activeYearId = "year_3",
            dailyTargetHours = 6,
            defaultMarks = ExamMarksOption.TEN,
            themeMode = ThemeMode.DARK
        )

        val saved = repository.studentPreferences.first()
        assertTrue(saved.onboardingCompleted)
        assertEquals("Dr. Ananya", saved.studentName)
        assertEquals("MUHS", saved.universityName)
        assertEquals(6, saved.dailyTargetHours)
        assertEquals(ExamMarksOption.TEN, saved.defaultMarks)
        assertEquals(ThemeMode.DARK, saved.themeMode)
    }
}
