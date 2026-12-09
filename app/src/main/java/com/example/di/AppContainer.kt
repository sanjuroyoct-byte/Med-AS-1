package com.example.di

import android.content.Context
import android.util.Log
import com.example.data.ai.HandwrittenAiEvaluator
import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.college.CollegeExamRepository
import com.example.data.college.HandwrittenAnswerRepository
import com.example.data.college.SyllabusImportParser
import com.example.data.importer.TmQuestionBankImporter
import com.example.data.local.MedAsDatabase
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.data.repository.SyllabusRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Uncaught coroutine exception in AppContainer scope", throwable)
    }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    val database: MedAsDatabase by lazy { MedAsDatabase.getInstance(appContext) }
    val preferencesDataStore: StudentPreferencesDataStore by lazy {
        StudentPreferencesDataStore(appContext)
    }
    private val importer: TmQuestionBankImporter by lazy {
        TmQuestionBankImporter(appContext, database.medAsDao())
    }
    private val noteGenerator: SmartExamNoteGenerator by lazy {
        SmartExamNoteGenerator(appContext)
    }

    val syllabusRepository: SyllabusRepository by lazy {
        SyllabusRepository(
            context = appContext,
            dao = database.medAsDao(),
            preferencesStore = preferencesDataStore,
            importer = importer,
            noteGenerator = noteGenerator
        ).also { repo ->
            appScope.launch {
                try {
                    repo.ensureOfficialTmBanksImported()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to import initial TM question banks safely", t)
                }
            }
        }
    }

    val syllabusImportParser: SyllabusImportParser by lazy {
        SyllabusImportParser(appContext)
    }

    val handwrittenAiEvaluator: HandwrittenAiEvaluator by lazy {
        HandwrittenAiEvaluator(appContext)
    }

    val collegeExamRepository: CollegeExamRepository by lazy {
        CollegeExamRepository(appContext)
    }

    val handwrittenAnswerRepository: HandwrittenAnswerRepository by lazy {
        HandwrittenAnswerRepository(appContext)
    }

    val networkConnectivityMonitor: com.example.data.offline.NetworkConnectivityMonitor by lazy {
        com.example.data.offline.NetworkConnectivityMonitor(appContext)
    }

    val inbuiltSmartNoteProvider: com.example.data.notes.InbuiltSmartNoteProvider by lazy {
        com.example.data.notes.InbuiltSmartNoteProvider(appContext)
    }

    val offlinePackRepository: com.example.data.offline.OfflinePackRepository by lazy {
        com.example.data.offline.OfflinePackRepository(
            dao = database.medAsDao(),
            learningDao = database.learningDao(),
            inbuiltProvider = inbuiltSmartNoteProvider
        )
    }

    val strictTheoryAiEvaluator: com.example.data.ai.StrictTheoryAiEvaluator by lazy {
        com.example.data.ai.StrictTheoryAiEvaluator(appContext)
    }

    val academicManagementRepository: com.example.data.academic.AcademicManagementRepository by lazy {
        com.example.data.academic.AcademicManagementRepository(
            context = appContext,
            dao = database.academicAssessmentDao(),
            aiEvaluator = strictTheoryAiEvaluator,
            postTestReviewDao = database.postTestReviewDao()
        ).also { repo ->
            repo.onDailyProgressUpdated = { studentUid, studentName, epochDay, topicsDone, testSubmitted ->
                parentDailyReviewRepository.recordStudentDailyCompletionSignal(
                    studentUid = studentUid,
                    studentName = studentName,
                    academicEpochDay = epochDay,
                    topicsCompleted = topicsDone,
                    dailyTestSubmitted = testSubmitted
                )
            }
        }
    }

    val postTestReviewRepository: com.example.data.academic.PostTestReviewRepository by lazy {
        com.example.data.academic.PostTestReviewRepository(
            context = appContext,
            academicDao = database.academicAssessmentDao(),
            postTestDao = database.postTestReviewDao(),
            parentDao = database.parentLinkingDao()
        )
    }

    val parentMonitoringRepository: com.example.data.parent.ParentMonitoringRepository by lazy {
        com.example.data.parent.ParentMonitoringRepository(
            context = appContext,
            parentDao = database.parentLinkingDao(),
            academicDao = database.academicAssessmentDao()
        )
    }

    val parentDailyReviewRepository: com.example.data.parent.ParentDailyReviewRepository by lazy {
        com.example.data.parent.ParentDailyReviewRepository(
            context = appContext,
            parentDao = database.parentLinkingDao(),
            academicDao = database.academicAssessmentDao()
        )
    }

    val aiNotesStudioEngine: com.example.data.notesstudio.AiNotesStudioEngine by lazy {
        com.example.data.notesstudio.AiNotesStudioEngine(appContext)
    }

    val aiNotesStudioRepository: com.example.data.notesstudio.AiNotesStudioRepository by lazy {
        com.example.data.notesstudio.AiNotesStudioRepository(
            context = appContext,
            dao = database.aiNotesStudioDao(),
            aiBackend = aiNotesStudioEngine
        )
    }

    val visualStudioAiGenerator: com.example.data.visualstudio.VisualStudioAiGenerator by lazy {
        com.example.data.visualstudio.VisualStudioAiGenerator(appContext)
    }

    val visualStudioRepository: com.example.data.visualstudio.VisualStudioRepository by lazy {
        com.example.data.visualstudio.VisualStudioRepository(
            context = appContext,
            dao = database.visualStudioDao(),
            syllabusDao = database.medAsDao(),
            aiGenerator = visualStudioAiGenerator
        )
    }

    val questionChecklistRepository: com.example.data.checklist.QuestionChecklistRepository by lazy {
        com.example.data.checklist.QuestionChecklistRepository(
            context = appContext,
            dao = database.questionChecklistDao()
        )
    }

    private companion object {
        const val TAG = "AppContainer"
    }
}
