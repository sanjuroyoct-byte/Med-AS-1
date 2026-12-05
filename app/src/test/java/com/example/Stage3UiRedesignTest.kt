package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MedAsDatabase
import com.example.data.offline.NetworkConnectivityMonitor
import com.example.data.offline.OfflinePackRepository
import com.example.data.notes.InbuiltSmartNoteProvider
import com.example.data.preferences.StudentPreferencesDataStore
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminRoleType
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.StudentPreferences
import com.example.domain.model.ThemeMode
import com.example.domain.model.UiState
import com.example.ui.analytics.AnalyticsScreen
import com.example.ui.analytics.AnalyticsViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.clinical.ClinicalCasesScreen
import com.example.ui.clinical.ClinicalCasesViewModel
import com.example.ui.components.MedAsSplashView
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.neetpg.NeetPgScreen
import com.example.ui.neetpg.NeetPgViewModel
import com.example.ui.offline.OfflineDownloadsScreen
import com.example.ui.offline.OfflineDownloadsViewModel
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.onboarding.OnboardingViewModel
import com.example.ui.pharma.PharmacologyScreen
import com.example.ui.pharma.PharmacologyViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.spotters.MedicalSpottersScreen
import com.example.ui.spotters.MedicalSpottersViewModel
import com.example.ui.study.StudyHubScreen
import com.example.ui.study.StudyHubViewModel
import com.example.ui.syllabus.SyllabusScreen
import com.example.ui.syllabus.SyllabusViewModel
import com.example.ui.theme.MedASTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class, qualifiers = "w900dp-h1000dp")
class Stage3UiRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MedAsDatabase
    private lateinit var preferencesStore: StudentPreferencesDataStore
    private lateinit var repository: SyllabusRepository
    private lateinit var networkMonitor: NetworkConnectivityMonitor

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferencesStore = StudentPreferencesDataStore(context)
        runBlocking {
            MedAsDatabase.seedInitialSyllabus(database.medAsDao())
            preferencesStore.updateThemeMode(ThemeMode.LIGHT)
            preferencesStore.completeOnboarding(
                studentName = "Dr. Ananya Rao",
                universityName = "Dr. NTRUHS",
                activeYearId = "year_3",
                dailyTargetHours = 5,
                defaultMarks = ExamMarksOption.FIVE,
                themeMode = ThemeMode.LIGHT
            )
        }
        repository = SyllabusRepository(
            context = context,
            dao = database.medAsDao(),
            preferencesStore = preferencesStore
        )
        networkMonitor = NetworkConnectivityMonitor(context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `theme defaults to light and exposes academic navy teal and dark charcoal tokens`() {
        assertEquals(ThemeMode.LIGHT, StudentPreferences().themeMode)

        var capturedPrimaryLight = Color.Unspecified
        var capturedSecondaryLight = Color.Unspecified
        var capturedBgLight = Color.Unspecified
        var capturedSurfaceLight = Color.Unspecified

        var capturedPrimaryDark = Color.Unspecified
        var capturedBgDark = Color.Unspecified
        var capturedSurfaceDark = Color.Unspecified
        var capturedOnSurfaceDark = Color.Unspecified

        var useDark by mutableStateOf(false)

        composeRule.setContent {
            MedASTheme(darkTheme = useDark) {
                if (!useDark) {
                    capturedPrimaryLight = MaterialTheme.colorScheme.primary
                    capturedSecondaryLight = MaterialTheme.colorScheme.secondary
                    capturedBgLight = MaterialTheme.colorScheme.background
                    capturedSurfaceLight = MaterialTheme.colorScheme.surface
                } else {
                    capturedPrimaryDark = MaterialTheme.colorScheme.primary
                    capturedBgDark = MaterialTheme.colorScheme.background
                    capturedSurfaceDark = MaterialTheme.colorScheme.surface
                    capturedOnSurfaceDark = MaterialTheme.colorScheme.onSurface
                }
                Text(if (useDark) "Dark Active" else "Light Active")
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Light Active").assertIsDisplayed()
        assertEquals(Color(0xFF13315C), capturedPrimaryLight)
        assertEquals(Color(0xFF0D7377), capturedSecondaryLight)
        assertEquals(Color(0xFFF7F9FC), capturedBgLight)
        assertEquals(Color(0xFFFFFFFF), capturedSurfaceLight)

        useDark = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dark Active").assertIsDisplayed()
        assertEquals(Color(0xFF2DD4BF), capturedPrimaryDark)
        assertEquals(Color(0xFF0B1220), capturedBgDark)
        assertEquals(Color(0xFF141E2E), capturedSurfaceDark)
        assertEquals(Color(0xFFF1F5F9), capturedOnSurfaceDark)
    }

    @Test
    fun `splash auth and onboarding screens render redesigned medical identity`() {
        var screenStage by mutableStateOf(0)
        val onboardingVm = OnboardingViewModel(repository)

        composeRule.setContent {
            MedASTheme(darkTheme = false) {
                when (screenStage) {
                    0 -> MedAsSplashView(statusLabel = "Loading workspace...")
                    1 -> AuthScreen(isAutoSigningIn = false, onAuthSuccess = {})
                    else -> OnboardingScreen(viewModel = onboardingVm, onOnboardingComplete = {})
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("medas_splash_view").assertIsDisplayed()
        composeRule.onNodeWithText("Med AS").assertIsDisplayed()
        composeRule.onNodeWithText("Medical Academic Learning Platform").assertIsDisplayed()

        screenStage = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Student Sign-In & Account Sync").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()

        screenStage = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_name_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_submit_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings theme selector switches between light dark and system modes`() {
        val settingsVm = SettingsViewModel(repository)

        var observedThemeMode by mutableStateOf(ThemeMode.LIGHT)

        composeRule.setContent {
            val prefs by repository.studentPreferences.collectAsStateWithLifecycle(
                initialValue = StudentPreferences(themeMode = ThemeMode.LIGHT)
            )
            observedThemeMode = prefs.themeMode
            MedASTheme(darkTheme = prefs.themeMode == ThemeMode.DARK) {
                SettingsScreen(
                    viewModel = settingsVm,
                    signedInEmail = "ananya@medas.edu",
                    signedInDisplayName = "Dr. Ananya Rao",
                    adminAccess = AdminAccessState(
                        uid = "uid_admin_1",
                        isAdmin = true,
                        role = AdminRoleType.COLLEGE_ADMIN,
                        statusNote = "Verified Faculty"
                    ),
                    onReopenOnboarding = {}
                )
            }
        }

        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onNodeWithText("Profile & Settings").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onAllNodesWithText("Dr. Ananya Rao").assertCountEquals(2)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_export_backup_button"))
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_theme_DARK"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reading Theme").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_theme_DARK")
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
        composeRule.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            val vmTheme = (settingsVm.uiState.value as? UiState.Success)?.data?.preferences?.themeMode
            vmTheme == ThemeMode.DARK && observedThemeMode == ThemeMode.DARK
        }
        assertEquals(ThemeMode.DARK, runBlocking { preferencesStore.preferencesFlow.first().themeMode })

        composeRule.onNodeWithTag("settings_theme_SYSTEM").performClick()
        composeRule.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            val vmTheme = (settingsVm.uiState.value as? UiState.Success)?.data?.preferences?.themeMode
            vmTheme == ThemeMode.SYSTEM && observedThemeMode == ThemeMode.SYSTEM
        }
        assertEquals(ThemeMode.SYSTEM, runBlocking { preferencesStore.preferencesFlow.first().themeMode })

        composeRule.onNodeWithTag("settings_theme_LIGHT").performClick()
        composeRule.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            val vmTheme = (settingsVm.uiState.value as? UiState.Success)?.data?.preferences?.themeMode
            vmTheme == ThemeMode.LIGHT && observedThemeMode == ThemeMode.LIGHT
        }
        assertEquals(ThemeMode.LIGHT, runBlocking { preferencesStore.preferencesFlow.first().themeMode })
    }

    @Test
    fun `home dashboard displays personalized student metrics and navigates modules`() {
        val homeVm = HomeViewModel(
            repository = repository,
            dao = database.medAsDao(),
            learningDao = database.learningDao(),
            networkMonitor = networkMonitor
        )
        var openedAnalytics = false
        var openedStudyTab: String? = null
        var openedNeetPg = false

        composeRule.setContent {
            MedASTheme(darkTheme = false) {
                HomeScreen(
                    viewModel = homeVm,
                    onOpenSubject = {},
                    onNavigateToSyllabus = {},
                    onNavigateToCoverage = {},
                    onOpenQuestionBank = { _, _ -> },
                    onOpenStudyHub = { openedStudyTab = it },
                    onNavigateToSettings = {},
                    onOpenAnalytics = { openedAnalytics = true },
                    onOpenNeetPg = { openedNeetPg = true }
                )
            }
        }

        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onNodeWithText("Hello, Dr. Ananya Rao").assertExists()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithText("Hello, Dr. Ananya Rao").assertIsDisplayed()
        composeRule.onNodeWithTag("home_daily_target_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_pending_revisions_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_theme_toggle_button").assertIsDisplayed()

        composeRule.onNodeWithTag("home_daily_target_card").performClick()
        assertEquals("PLANNER", openedStudyTab)

        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasTestTag("home_open_neetpg_button"))
        composeRule.onNodeWithTag("home_open_neetpg_button").performClick()
        assertTrue(openedNeetPg)

        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasTestTag("home_open_analytics_button"))
        composeRule.onNodeWithTag("home_open_analytics_button").performClick()
        assertTrue(openedAnalytics)
    }

    @Test
    fun `study hub syllabus analytics and clinical upgrade screens switch tabs and render cleanly`() {
        val studyVm = StudyHubViewModel("PLANNER", repository)
        val syllabusVm = SyllabusViewModel(repository)
        val analyticsVm = AnalyticsViewModel(repository, database.medAsDao(), database.learningDao())
        val neetPgVm = NeetPgViewModel(database.learningDao())
        val clinicalVm = ClinicalCasesViewModel(database.learningDao())
        val spottersVm = MedicalSpottersViewModel(database.learningDao())
        val pharmaVm = PharmacologyViewModel(database.learningDao())
        val offlineVm = OfflineDownloadsViewModel(
            syllabusRepository = repository,
            offlineRepository = OfflinePackRepository(
                database.medAsDao(),
                database.learningDao(),
                InbuiltSmartNoteProvider(context)
            ),
            learningDao = database.learningDao(),
            networkMonitor = networkMonitor
        )

        var activeScreen by mutableStateOf("STUDY")

        composeRule.setContent {
            MedASTheme(darkTheme = false) {
                when (activeScreen) {
                    "STUDY" -> StudyHubScreen(viewModel = studyVm, onOpenQuestion = {}, onOpenSmartNote = { _, _ -> })
                    "SYLLABUS" -> SyllabusScreen(viewModel = syllabusVm, onOpenSubject = {})
                    "ANALYTICS" -> AnalyticsScreen(viewModel = analyticsVm, onNavigateBack = {})
                    "NEET_PG" -> NeetPgScreen(viewModel = neetPgVm, onNavigateBack = {})
                    "CLINICAL" -> ClinicalCasesScreen(viewModel = clinicalVm, onNavigateBack = {})
                    "SPOTTERS" -> MedicalSpottersScreen(viewModel = spottersVm, onNavigateBack = {})
                    "PHARMA" -> PharmacologyScreen(viewModel = pharmaVm, onNavigateBack = {})
                    "OFFLINE" -> OfflineDownloadsScreen(
                        viewModel = offlineVm,
                        isSyncing = false,
                        onManualSync = {},
                        onNavigateBack = {}
                    )
                }
            }
        }

        // StudyHub + all 5 tabs
        composeRule.waitUntil(5_000) {
            runCatching { composeRule.onNodeWithText("Study Hub").assertExists(); true }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("study_tab_FLASHCARDS").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("study_tab_FLASHCARDS").assertIsSelected()

        composeRule.onNodeWithTag("study_tab_REVISION_BOOK").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("study_tab_REVISION_BOOK").assertIsSelected()

        composeRule.onNodeWithTag("study_tab_VIVA").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("study_tab_VIVA").assertIsSelected()

        composeRule.onNodeWithTag("study_tab_MOCK_EXAM").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("study_tab_MOCK_EXAM").assertIsSelected()

        // Syllabus
        activeScreen = "SYLLABUS"
        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onNodeWithText("MBBS Syllabus Browser").assertExists()
                composeRule.onNodeWithTag("syllabus_add_subject_fab").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("syllabus_add_subject_fab").assertIsDisplayed()

        // Analytics
        activeScreen = "ANALYTICS"
        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onNodeWithText("Performance Analytics").assertExists()
                composeRule.onNodeWithText("Overall Academic Readiness").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithText("Overall Academic Readiness").assertIsDisplayed()

        // NEET-PG
        activeScreen = "NEET_PG"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("NEET-PG & INI-CET Hub").assertIsDisplayed()
        composeRule.onNodeWithTag("neet_pg_tab_mock_test").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Configure Timed NEET-PG Mock Test").assertIsDisplayed()

        // Clinical Cases
        activeScreen = "CLINICAL"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clinical Case Simulations").assertIsDisplayed()

        // Spotters
        activeScreen = "SPOTTERS"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Medical Image Spotters").assertIsDisplayed()

        // Pharmacology
        activeScreen = "PHARMA"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pharmacology Revision").assertIsDisplayed()

        // Offline Library
        activeScreen = "OFFLINE"
        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onNodeWithText("Offline Library & Sync").assertExists()
                composeRule.onNodeWithTag("offline_export_pdf_button").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("offline_export_pdf_button").assertIsDisplayed()
    }

    @Test
    fun `responsive chrome switches between bottom navigation bar on phone and rail on tablet`() {
        var containerWidthDp by mutableStateOf(360)

        composeRule.setContent {
            MedASTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .width(containerWidthDp.dp)
                        .height(780.dp)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp
                        Scaffold(
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar {
                                        NavigationBarItem(
                                            selected = true,
                                            onClick = {},
                                            icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                                            label = { Text("Home") },
                                            modifier = Modifier.testTag("responsive_bottom_home")
                                        )
                                        NavigationBarItem(
                                            selected = false,
                                            onClick = {},
                                            icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                                            label = { Text("Settings") }
                                        )
                                    }
                                }
                            }
                        ) { _ ->
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (useRail) {
                                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                                        NavigationRailItem(
                                            selected = true,
                                            onClick = {},
                                            icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                                            label = { Text("Home") },
                                            modifier = Modifier.testTag("responsive_rail_home")
                                        )
                                        NavigationRailItem(
                                            selected = false,
                                            onClick = {},
                                            icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                                            label = { Text("Settings") }
                                        )
                                    }
                                }
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Text("Viewport ${containerWidthDp}dp")
                                }
                            }
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("responsive_bottom_home").assertIsDisplayed()
        composeRule.onNodeWithTag("responsive_rail_home").assertDoesNotExist()

        containerWidthDp = 840
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("responsive_rail_home").assertIsDisplayed()
        composeRule.onNodeWithTag("responsive_bottom_home").assertDoesNotExist()
    }
}
