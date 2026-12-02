package com.example.di

import android.content.Context
import com.example.data.ai.SmartExamNoteGenerator
import com.example.data.importer.TmQuestionBankImporter
import com.example.data.local.MedAsDatabase
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.data.repository.SyllabusRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database: MedAsDatabase by lazy { MedAsDatabase.getInstance(appContext) }
    private val preferencesDataStore: StudentPreferencesDataStore by lazy {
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
                repo.ensureOfficialTmBanksImported()
            }
        }
    }
}
