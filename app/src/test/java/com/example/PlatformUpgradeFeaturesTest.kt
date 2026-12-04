package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.analytics.AnalyticsAggregator
import com.example.data.clinical.ClinicalCaseProvider
import com.example.data.local.ClinicalCaseProgressEntity
import com.example.data.local.FlashcardEntity
import com.example.data.local.MedAsDatabase
import com.example.data.local.NeetPgMockAttemptEntity
import com.example.data.local.NeetPgQuestionAttemptEntity
import com.example.data.local.PharmaMasteryEntity
import com.example.data.local.SmartExamNoteEntity
import com.example.data.local.SpotterAttemptEntity
import com.example.data.local.StudySessionLogEntity
import com.example.data.neetpg.NeetPgBankProvider
import com.example.data.notes.InbuiltSmartNoteProvider
import com.example.data.offline.OfflinePackRepository
import com.example.data.pharma.PharmacologyCatalogProvider
import com.example.data.repository.SyllabusRepository
import com.example.data.spotters.MedicalSpotterProvider
import com.example.domain.model.CoverageOverview
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.Stage4StudySummary
import com.example.domain.model.StudentPreferences
import com.example.domain.model.Subject
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class)
class PlatformUpgradeFeaturesTest {

    private lateinit var context: Context
    private lateinit var db: MedAsDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `default theme mode is LIGHT`() {
        val prefs = StudentPreferences()
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
    }

    @Test
    fun `migration 6 to 7 creates all learning extension tables without data loss`() {
        val dbFile = File(context.cacheDir, "migration_test_6_7.db")
        if (dbFile.exists()) dbFile.delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(6) {
            override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `study_plan_tasks` (`id` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL)")
                db.execSQL("INSERT INTO `study_plan_tasks` (`id`, `title`) VALUES ('t_old', 'Preserve ENT task')")
            }

            override fun onUpgrade(
                db: androidx.sqlite.db.SupportSQLiteDatabase,
                oldVersion: Int,
                newVersion: Int
            ) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(callback)
                .build()
        )
        val sqlite = helper.writableDatabase
        MedAsDatabase.MIGRATION_6_7.migrate(sqlite)

        sqlite.query("SELECT title FROM study_plan_tasks WHERE id = 't_old'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Preserve ENT task", cursor.getString(0))
        }

        val expectedTables = listOf(
            "neet_pg_question_attempts",
            "neet_pg_mock_attempts",
            "clinical_case_progress",
            "spotter_attempts",
            "pharma_mastery",
            "study_session_logs",
            "offline_download_packs"
        )
        expectedTables.forEach { table ->
            sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'").use { cursor ->
                assertTrue("Expected migrated table $table", cursor.moveToFirst())
            }
        }
        helper.close()
        dbFile.delete()
    }

    @Test
    fun `curated NEET PG, clinical cases, spotters, and pharma catalogs are valid and persist to DAO`() = runBlocking {
        assertTrue(NeetPgBankProvider.questions.size >= 20)
        NeetPgBankProvider.questions.forEach { q ->
            assertEquals(4, q.options.size)
            assertTrue(q.correctIndex in 0..3)
            assertTrue(q.explanation.isNotBlank())
            assertTrue(q.highYieldPearl.isNotBlank())
        }

        assertTrue(ClinicalCaseProvider.cases.size >= 5)
        ClinicalCaseProvider.cases.forEach { c ->
            assertTrue(c.stages.size >= 2)
            c.stages.forEach { s ->
                assertEquals(4, s.options.size)
                assertTrue(s.correctIndex in 0..3)
            }
        }

        assertTrue(MedicalSpotterProvider.spotters.size >= 8)
        assertTrue(PharmacologyCatalogProvider.drugs.size >= 12)

        val lDao = db.learningDao()
        val now = System.currentTimeMillis()
        lDao.upsertNeetPgQuestionAttempt(
            NeetPgQuestionAttemptEntity("pg_ent_01", "ENT", "Cholesteatoma", 0, true, 30, now, false)
        )
        lDao.upsertNeetPgMockAttempt(
            NeetPgMockAttemptEntity("mock_pg_1", "10Q Mock", "All Subjects", 10, 8, 1, 1, 31, 40, 9, now, false)
        )
        lDao.upsertClinicalCaseProgress(
            ClinicalCaseProgressEntity("case_stemi_01", "Medicine", 4, true, 100, now)
        )
        lDao.upsertSpotterAttempt(
            SpotterAttemptEntity("spot_ecg_stemi", "ECG", true, now)
        )
        lDao.upsertPharmaMastery(
            PharmaMasteryEntity("drug_atropine", "Muscarinic Antagonist", isMastered = true, isBookmarked = true, updatedAtEpochMs = now)
        )
        lDao.insertStudySessionLog(
            StudySessionLogEntity("log_1", "NEET_PG_MOCK", "ENT", 45, now / 86_400_000L, now, false)
        )

        assertEquals(1, lDao.getAllNeetPgMockAttemptsSync().size)
        assertEquals(31, lDao.getAllNeetPgMockAttemptsSync().first().scoreMarks)
        assertEquals(1, lDao.observeClinicalCaseProgress().first().size)
        assertEquals(1, lDao.observeSpotterAttempts().first().size)
        assertTrue(lDao.getPharmaMasteryByIdSync("drug_atropine")?.isMastered == true)
        assertEquals(45, lDao.getAllStudySessionLogsSync().first().durationMinutes)
    }

    @Test
    fun `analytics aggregator computes study hours, accuracy, weak areas, and recommendations`() {
        val now = System.currentTimeMillis()
        val subjects = listOf(
            Subject(
                id = "subj_ent",
                yearId = "year_3",
                name = "Otorhinolaryngology (ENT)",
                shortCode = "ENT",
                description = "",
                isTmSupported = true,
                isCustom = false,
                orderIndex = 1,
                chapterCount = 10,
                topicCount = 40,
                questionCount = 80,
                completedCount = 60,
                highYieldCount = 15
            ),
            Subject(
                id = "subj_ophth",
                yearId = "year_3",
                name = "Ophthalmology",
                shortCode = "OPHT",
                description = "",
                isTmSupported = true,
                isCustom = false,
                orderIndex = 2,
                chapterCount = 10,
                topicCount = 30,
                questionCount = 50,
                completedCount = 5,
                highYieldCount = 5
            )
        )
        val snapshot = AnalyticsAggregator.compute(
            preferences = StudentPreferences(studentName = "Dr. Ananya", dailyTargetHours = 4),
            subjects = subjects,
            coverage = CoverageOverview(totalImportedQuestions = 100, completedAnswers = 45, awaitingVerificationCount = 10, highYieldTotal = 40, highYieldCompleted = 18),
            stage4Summary = Stage4StudySummary(todayPendingTasks = 3, todayCompletedTasks = 4, dueFlashcards = 5, totalFlashcards = 12, revisionBookCount = 6, masteredVivaStations = 2, totalVivaStations = 6),
            flashcards = listOf(
                FlashcardEntity("f1", null, "subj_ent", "ENT", "Ear", "Q", "A", null, false, 1, 1, 2.5f, now - 1000, null, now)
            ),
            theoryMocks = emptyList(),
            neetPgAttempts = listOf(
                NeetPgQuestionAttemptEntity("pg_1", "ENT", "CSOM", 0, true, 30, now, false),
                NeetPgQuestionAttemptEntity("pg_2", "Ophthalmology", "Glaucoma", 2, false, 40, now, false)
            ),
            neetPgMocks = listOf(
                NeetPgMockAttemptEntity("m1", "Mock 1", "ENT", 10, 7, 2, 1, 26, 40, 10, now, false)
            ),
            clinicalProgress = listOf(ClinicalCaseProgressEntity("c1", "ENT", 3, true, 100, now)),
            spotterAttempts = listOf(SpotterAttemptEntity("s1", "ECG", true, now)),
            pharmaMastery = listOf(PharmaMasteryEntity("d1", "ANS", isMastered = true, isBookmarked = false, updatedAtEpochMs = now)),
            studyLogs = listOf(StudySessionLogEntity("l1", "SELF_STUDY", "Ophthalmology", 60, now / 86_400_000L, now, false)),
            recentNotes = emptyList(),
            nowMs = now
        )

        assertEquals(50, snapshot.neetPgAccuracyPercent)
        assertEquals(60, snapshot.todayStudiedMinutes)
        assertTrue(snapshot.recommendations.isNotEmpty())
        assertTrue(snapshot.testHistory.isNotEmpty())
        assertTrue(snapshot.weakAreas.isNotEmpty())
    }

    @Test
    fun `offline pack repository caches notes and preserves verified user notes`() = runBlocking {
        MedAsDatabase.seedInitialSyllabus(db.medAsDao())
        val seededRepo = SyllabusRepository(
            context = context,
            dao = db.medAsDao(),
            preferencesStore = com.example.data.preferences.StudentPreferencesDataStore(context)
        )
        seededRepo.ensureOfficialTmBanksImported()

        val entQuestions = db.medAsDao().observeQuestionsBySubject("subj_ent").first()
        assertTrue(entQuestions.isNotEmpty())
        val firstQ = entQuestions.first()

        // Pre-insert a user-verified custom note that must NOT be overwritten
        db.medAsDao().upsertSmartNote(
            SmartExamNoteEntity(
                id = "${firstQ.id}_5m",
                questionId = firstQ.id,
                marks = 5,
                level1Understand = "CUSTOM_VERIFIED_NOTE",
                level2Learn = "Verified points",
                sectionsJson = "[]",
                comparisonTablesJson = "[]",
                flowchartJson = null,
                diagramsJson = "[]",
                vivaPearlsJson = "[]",
                isVerified = true,
                generatedAtEpochMs = System.currentTimeMillis(),
                originalQuestion = firstQ.originalText,
                subjectName = "Otorhinolaryngology (ENT)",
                chapterTitle = "Ear",
                diagramRefsJson = "[]",
                contentVersion = 3,
                generationStatus = NoteGenerationStatus.READY_COMPLETE.name,
                lastError = null,
                verifiedBackupJson = null
            )
        )

        val packRepo = OfflinePackRepository(db.medAsDao(), db.learningDao(), InbuiltSmartNoteProvider(context))
        val result = packRepo.downloadSubjectNotesPack("subj_ent", ExamMarksOption.FIVE)
        assertTrue(result.isSuccess)
        val pack = result.getOrThrow()
        assertEquals(entQuestions.size, pack.itemCount)

        val preservedNote = db.medAsDao().getSmartNoteSync(firstQ.id, 5)
        assertNotNull(preservedNote)
        assertEquals("CUSTOM_VERIFIED_NOTE", preservedNote?.level1Understand)
        assertTrue(preservedNote?.isVerified == true)

        val downloadedPacks = packRepo.observeDownloadedPacks().first()
        assertFalse(downloadedPacks.isEmpty())
    }
}
