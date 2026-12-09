package com.example.ui

import android.content.Context
import android.util.Log
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.di.AppContainer
import com.example.domain.model.AdminAccessState
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.ThemeMode
import com.example.ui.admin.MedSignAdminScreen
import com.example.ui.admin.MedSignAdminViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.CloudSyncViewModel
import com.example.ui.college.CollegeExamPrepScreen
import com.example.ui.college.CollegeExamPrepViewModel
import com.example.ui.components.MedAsSplashView
import com.example.ui.coverage.CoverageScreen
import com.example.ui.coverage.CoverageViewModel
import com.example.ui.home.ExamsWorkspaceScreen
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.home.LearnWorkspaceScreen
import com.example.ui.home.ProgressWorkspaceScreen
import com.example.data.academic.AcademicDateUtils
import com.example.ui.navigation.AcademicAdminDashboardRoute
import com.example.ui.navigation.AdminNotesStudioRoute
import com.example.ui.navigation.AdminParentManagementRoute
import com.example.ui.navigation.AdminVisualStudioRoute
import com.example.ui.navigation.AnalyticsRoute
import com.example.ui.navigation.ChapterDetailRoute
import com.example.ui.navigation.ClinicalCasesRoute
import com.example.ui.navigation.CollegeExamPrepRoute
import com.example.ui.navigation.CoverageRoute
import com.example.ui.navigation.DailyScheduleRoute
import com.example.ui.navigation.DailyTheoryTestRoute
import com.example.ui.navigation.ExamsWorkspaceRoute
import com.example.ui.navigation.FormalExamCentreRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.LearnWorkspaceRoute
import com.example.ui.navigation.MedSignAdminRoute
import com.example.ui.navigation.MedicalSpottersRoute
import com.example.ui.navigation.MyWrittenAnswersRoute
import com.example.ui.navigation.NeetPgRoute
import com.example.ui.navigation.OfflineDownloadsRoute
import com.example.ui.navigation.OnboardingRoute
import com.example.ui.navigation.ParentPortalRoute
import com.example.ui.navigation.PharmacologyRoute
import com.example.ui.navigation.PostTestReviewRoute
import com.example.ui.navigation.ProgressWorkspaceRoute
import com.example.ui.navigation.QuestionBankRoute
import com.example.ui.navigation.QuestionChecklistRoute
import com.example.ui.navigation.QuestionDetailRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SmartExamNoteRoute
import com.example.ui.navigation.StudentGuardianSharingRoute
import com.example.ui.navigation.StudentTopicStudyRoute
import com.example.ui.navigation.StudyHubRoute
import com.example.ui.navigation.SubjectDetailRoute
import com.example.ui.navigation.SyllabusRoute
import com.example.ui.navigation.VisualLearningStudioRoute
import com.example.ui.navigation.WrittenAnswerResultRoute
import com.example.ui.notes.SmartExamNoteScreen
import com.example.ui.notes.SmartExamNoteViewModel
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.onboarding.OnboardingViewModel
import com.example.ui.questions.QuestionBankScreen
import com.example.ui.questions.QuestionBankViewModel
import com.example.ui.questions.QuestionDetailScreen
import com.example.ui.questions.QuestionDetailViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.study.StudyHubScreen
import com.example.ui.study.StudyHubViewModel
import com.example.ui.syllabus.ChapterDetailScreen
import com.example.ui.syllabus.ChapterDetailViewModel
import com.example.ui.syllabus.SubjectDetailScreen
import com.example.ui.syllabus.SubjectDetailViewModel
import com.example.ui.syllabus.SyllabusScreen
import com.example.ui.syllabus.SyllabusViewModel
import com.example.ui.theme.MedASTheme
import com.example.ui.written.MyWrittenAnswersScreen
import com.example.ui.written.MyWrittenAnswersViewModel
import com.example.ui.written.WrittenAnswerResultScreen
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private data class TopLevelDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: Any,
    val testTag: String
)

private fun safeFirebaseAuth(context: Context): Result<FirebaseAuth> {
    return runCatching {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        check(FirebaseApp.getApps(appContext).isNotEmpty()) {
            "Firebase is not initialized in this build. Please verify app/google-services.json matches com.aistudio.medas.qrmkpt and rebuild."
        }
        Firebase.auth
    }.onFailure { error ->
        Log.e("MedAsApp", "FirebaseAuth initialization failed", error)
    }
}

@Composable
fun MedAsApp(container: AppContainer) {
    val context = LocalContext.current
    val repository = container.syllabusRepository
    val prefsState by repository.studentPreferences.collectAsStateWithLifecycle(initialValue = null)

    val currentPrefs = prefsState
    val darkTheme = when (currentPrefs?.themeMode ?: ThemeMode.LIGHT) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val authResult = remember(context) { safeFirebaseAuth(context) }
    val auth = authResult.getOrNull()
    if (auth == null) {
        val initMessage = authResult.exceptionOrNull()?.localizedMessage
            ?: "Firebase failed to initialize."
        MedASTheme(darkTheme = darkTheme) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Firebase Configuration Required",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = initMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    MedASTheme(darkTheme = darkTheme) {
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) {
            runCatching { CredentialManager.create(context) }
                .onFailure { Log.e("MedAsApp", "CredentialManager.create failed", it) }
                .getOrNull()
        }
        var isAutoSigningIn by remember { mutableStateOf(false) }
        var manualSignOutRequested by remember { mutableStateOf(false) }
        val rolePrefs = remember(context) {
            context.getSharedPreferences("medas_auth_role_prefs", Context.MODE_PRIVATE)
        }
        var pendingSelectedRole by remember { mutableStateOf<MedAsUserRole?>(null) }

        LaunchedEffect(currentUser?.uid, manualSignOutRequested, credentialManager) {
            if (currentUser == null && !manualSignOutRequested && credentialManager != null) {
                isAutoSigningIn = true
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { isAutoSigningIn = false },
                    onUnauthenticated = { isAutoSigningIn = false },
                    scope = scope
                )
            } else {
                isAutoSigningIn = false
            }
        }

        val activeUser = currentUser
        if (activeUser == null) {
            AuthScreen(
                isAutoSigningIn = isAutoSigningIn,
                onAuthSuccess = { manualSignOutRequested = false },
                onRoleSelected = { role -> pendingSelectedRole = role }
            )
            return@MedASTheme
        }

        // Persist role chosen on AuthScreen for this UID
        LaunchedEffect(activeUser.uid, pendingSelectedRole) {
            val chosen = pendingSelectedRole
            if (chosen != null) {
                rolePrefs.edit().putString("role_${activeUser.uid}", chosen.name).apply()
            }
        }

        if (currentPrefs == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                MedAsSplashView(statusLabel = "Initializing MED SIGN...")
            }
            return@MedASTheme
        }

        key(activeUser.uid) {
            val cloudSyncViewModel: CloudSyncViewModel = viewModel(
                key = activeUser.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        CloudSyncViewModel(
                            cloudRepository = CloudSyncRepository(db, auth),
                            syllabusRepository = repository,
                            dao = container.database.medAsDao(),
                            learningDao = container.database.learningDao(),
                            prefsStore = container.preferencesDataStore,
                            currentUserId = activeUser.uid,
                            networkMonitor = container.networkConnectivityMonitor
                        )
                    }
                }
            )
            val syncSummary by cloudSyncViewModel.syncSummary.collectAsStateWithLifecycle()

            val adminAccess by remember(activeUser.uid) {
                container.collegeExamRepository.observeAdminAccess(activeUser.uid)
            }.collectAsStateWithLifecycle(initialValue = AdminAccessState(uid = activeUser.uid, email = activeUser.email))

            val storedRoleName = remember(activeUser.uid, pendingSelectedRole) {
                pendingSelectedRole?.name
                    ?: rolePrefs.getString("role_${activeUser.uid}", null)
            }
            val isAdminSession = storedRoleName == MedAsUserRole.ADMIN.name
            val isParentSession = storedRoleName == MedAsUserRole.PARENT.name && !isAdminSession

            // Register student_profiles ONLY for Student sessions (never register Admin or Parent sessions as students)
            LaunchedEffect(
                activeUser.uid,
                currentPrefs.studentName,
                currentPrefs.universityName,
                currentPrefs.activeYearId,
                adminAccess.isAdmin,
                isParentSession,
                isAdminSession
            ) {
                if (!isParentSession && !isAdminSession) {
                    val resolvedName = currentPrefs.studentName.ifBlank { activeUser.displayName ?: "MBBS Student" }
                    val yearLabel = when (currentPrefs.activeYearId) {
                        "year_1" -> "MBBS Year 1"
                        "year_2" -> "MBBS Year 2"
                        "year_3_part_1" -> "MBBS Year 3 Part 1"
                        "year_3_part_2" -> "MBBS Year 3 Part 2"
                        else -> "MBBS"
                    }
                    container.parentMonitoringRepository.registerOrSyncStudentProfile(
                        studentUid = activeUser.uid,
                        studentCode = "",
                        fullName = resolvedName,
                        email = activeUser.email.orEmpty(),
                        collegeName = currentPrefs.universityName,
                        academicYearLabel = yearLabel
                    )
                }
                container.parentMonitoringRepository.syncParentDataFromCloud(
                    actorUid = activeUser.uid,
                    isAdmin = adminAccess.isAdmin
                )
                container.parentDailyReviewRepository.syncReviewsFromCloud(
                    actorUid = activeUser.uid,
                    isAdmin = adminAccess.isAdmin
                )
                if (!isParentSession) {
                    container.academicManagementRepository.syncAllWithCloud(
                        isAdmin = adminAccess.isAdmin
                    )
                }
            }

            // Real-time Firestore snapshot listeners keep Student, Admin, and Parent phones in live sync
            LaunchedEffect(activeUser.uid, adminAccess.isAdmin, isParentSession) {
                launch {
                    container.parentMonitoringRepository
                        .observeCloudLinkingRealtime(actorUid = activeUser.uid, isAdmin = adminAccess.isAdmin)
                        .collect {}
                }
                if (!isParentSession) {
                    launch {
                        container.academicManagementRepository
                            .observeCloudAcademicRealtime(isAdmin = adminAccess.isAdmin)
                            .collect {}
                    }
                    launch {
                        container.parentDailyReviewRepository
                            .observeCloudReviewsRealtime(actorUid = activeUser.uid, isAdmin = adminAccess.isAdmin)
                            .collect {}
                    }
                    launch {
                        container.questionChecklistRepository
                            .observeCloudRealtime(studentUid = activeUser.uid)
                            .collect {}
                    }
                }
            }

            val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination

        val topLevelDestinations = listOf(
            TopLevelDestination(
                labelRes = R.string.nav_home,
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                route = HomeRoute,
                testTag = "nav_home"
            ),
            TopLevelDestination(
                labelRes = R.string.nav_learn,
                selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
                unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook,
                route = LearnWorkspaceRoute,
                testTag = "nav_learn"
            ),
            TopLevelDestination(
                labelRes = R.string.nav_exams,
                selectedIcon = Icons.Filled.Assignment,
                unselectedIcon = Icons.Outlined.Assignment,
                route = ExamsWorkspaceRoute,
                testTag = "nav_exams"
            ),
            TopLevelDestination(
                labelRes = R.string.nav_progress,
                selectedIcon = Icons.Filled.Analytics,
                unselectedIcon = Icons.Outlined.Analytics,
                route = ProgressWorkspaceRoute,
                testTag = "nav_progress"
            )
        )

        val showTopLevelChrome = currentDestination?.let { dest ->
            dest.hasRoute<HomeRoute>() ||
                dest.hasRoute<LearnWorkspaceRoute>() ||
                dest.hasRoute<ExamsWorkspaceRoute>() ||
                dest.hasRoute<ProgressWorkspaceRoute>()
        } ?: false

        val startDestination: Any = when {
            isAdminSession -> AcademicAdminDashboardRoute
            isParentSession -> ParentPortalRoute
            currentPrefs.onboardingCompleted -> HomeRoute
            else -> OnboardingRoute
        }

        fun navigateTopLevel(route: Any) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (showTopLevelChrome && !useNavigationRail) {
                        Column {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
                            )
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                            topLevelDestinations.forEach { item ->
                                val selected = when (item.route) {
                                    is HomeRoute -> currentDestination.hasRoute<HomeRoute>()
                                    is LearnWorkspaceRoute -> currentDestination.hasRoute<LearnWorkspaceRoute>()
                                    is ExamsWorkspaceRoute -> currentDestination.hasRoute<ExamsWorkspaceRoute>()
                                    is ProgressWorkspaceRoute -> currentDestination.hasRoute<ProgressWorkspaceRoute>()
                                    else -> false
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) {
                                                item.selectedIcon
                                            } else {
                                                item.unselectedIcon
                                            },
                                            contentDescription = stringResource(id = item.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(id = item.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showTopLevelChrome && useNavigationRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface,
                            header = {
                                com.example.ui.components.MedSignLogoMark(
                                    size = 44.dp,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                                )
                            }
                        ) {
                            topLevelDestinations.forEach { item ->
                                val selected = when (item.route) {
                                    is HomeRoute -> currentDestination.hasRoute<HomeRoute>()
                                    is LearnWorkspaceRoute -> currentDestination.hasRoute<LearnWorkspaceRoute>()
                                    is ExamsWorkspaceRoute -> currentDestination.hasRoute<ExamsWorkspaceRoute>()
                                    is ProgressWorkspaceRoute -> currentDestination.hasRoute<ProgressWorkspaceRoute>()
                                    else -> false
                                }
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) {
                                                item.selectedIcon
                                            } else {
                                                item.unselectedIcon
                                            },
                                            contentDescription = stringResource(id = item.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(id = item.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("${item.testTag}_rail")
                                )
                            }
                        }
                        VerticalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<OnboardingRoute> {
                            val vm: OnboardingViewModel = viewModel(
                                factory = OnboardingViewModel.Factory(repository)
                            )
                            OnboardingScreen(
                                viewModel = vm,
                                onOnboardingComplete = {
                                    navController.navigate(HomeRoute) {
                                        popUpTo<OnboardingRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable<HomeRoute> {
                            val vm: HomeViewModel = viewModel(
                                factory = HomeViewModel.Factory(
                                    repository = repository,
                                    dao = container.database.medAsDao(),
                                    learningDao = container.database.learningDao(),
                                    networkMonitor = container.networkConnectivityMonitor
                                )
                            )
                            HomeScreen(
                                viewModel = vm,
                                onOpenSubject = { subjectId ->
                                    navController.navigate(SubjectDetailRoute(subjectId))
                                },
                                onNavigateToSyllabus = { navController.navigate(SyllabusRoute) },
                                onNavigateToCoverage = { navController.navigate(CoverageRoute) },
                                onOpenQuestionBank = { subjectId, highYieldOnly ->
                                    navController.navigate(
                                        QuestionBankRoute(
                                            subjectId = subjectId,
                                            initialHighYieldOnly = highYieldOnly
                                        )
                                    )
                                },
                                onOpenStudyHub = { tabName ->
                                    navController.navigate(StudyHubRoute(initialTab = tabName))
                                },
                                onNavigateToSettings = { navController.navigate(SettingsRoute) },
                                onOpenCollegeExamPrep = {
                                    navController.navigate(CollegeExamPrepRoute())
                                },
                                onOpenMyWrittenAnswers = {
                                    navController.navigate(MyWrittenAnswersRoute())
                                },
                                onOpenAnalytics = {
                                    navController.navigate(AnalyticsRoute)
                                },
                                onOpenNeetPg = {
                                    navController.navigate(NeetPgRoute)
                                },
                                onOpenClinicalCases = {
                                    navController.navigate(ClinicalCasesRoute)
                                },
                                onOpenSpotters = {
                                    navController.navigate(MedicalSpottersRoute)
                                },
                                onOpenPharmacology = {
                                    navController.navigate(PharmacologyRoute)
                                },
                                onOpenOfflineDownloads = {
                                    navController.navigate(OfflineDownloadsRoute)
                                },
                                onOpenMedSignAdmin = if (adminAccess.isAdmin) {
                                    { navController.navigate(MedSignAdminRoute) }
                                } else null,
                                onOpenDailySchedule = {
                                    navController.navigate(DailyScheduleRoute)
                                },
                                onOpenDailyTheoryTest = {
                                    navController.navigate(DailyTheoryTestRoute(AcademicDateUtils.todayEpochDay()))
                                },
                                onOpenFormalExamCentre = {
                                    navController.navigate(FormalExamCentreRoute)
                                },
                                onOpenAcademicAdmin = if (adminAccess.isAdmin) {
                                    { navController.navigate(AcademicAdminDashboardRoute) }
                                } else null,
                                onOpenGuardianSharing = {
                                    navController.navigate(StudentGuardianSharingRoute)
                                },
                                onOpenApprovedNotesStudio = {
                                    navController.navigate(StudentTopicStudyRoute())
                                },
                                onOpenAdminNotesStudio = if (adminAccess.isAdmin) {
                                    { navController.navigate(AdminNotesStudioRoute) }
                                } else null,
                                onOpenPostTestReview = {
                                    navController.navigate(PostTestReviewRoute())
                                },
                                onOpenVisualLearningStudio = {
                                    navController.navigate(com.example.ui.navigation.VisualLearningStudioRoute())
                                },
                                onOpenAdminVisualStudio = if (adminAccess.isAdmin) {
                                    { navController.navigate(com.example.ui.navigation.AdminVisualStudioRoute) }
                                } else null,
                                onOpenQuestionChecklist = {
                                    navController.navigate(QuestionChecklistRoute)
                                },
                                isSyncing = syncSummary.isSyncing,
                                onManualSync = { cloudSyncViewModel.syncNow() }
                            )
                        }

                        composable<LearnWorkspaceRoute> {
                            LearnWorkspaceScreen(
                                onOpenVisualLearningStudio = {
                                    navController.navigate(VisualLearningStudioRoute())
                                },
                                onOpenQuestionChecklist = {
                                    navController.navigate(QuestionChecklistRoute)
                                },
                                onOpenSyllabus = {
                                    navController.navigate(SyllabusRoute)
                                },
                                onOpenApprovedNotes = {
                                    navController.navigate(StudentTopicStudyRoute())
                                },
                                onOpenQuestionBank = {
                                    navController.navigate(CoverageRoute)
                                },
                                onOpenOfflineDownloads = {
                                    navController.navigate(OfflineDownloadsRoute)
                                },
                                onOpenNeetPg = {
                                    navController.navigate(NeetPgRoute)
                                },
                                onOpenClinicalCases = {
                                    navController.navigate(ClinicalCasesRoute)
                                },
                                onOpenSpotters = {
                                    navController.navigate(MedicalSpottersRoute)
                                },
                                onOpenPharmacology = {
                                    navController.navigate(PharmacologyRoute)
                                }
                            )
                        }

                        composable<ExamsWorkspaceRoute> {
                            ExamsWorkspaceScreen(
                                onOpenDailyTheoryTest = {
                                    navController.navigate(DailyTheoryTestRoute(AcademicDateUtils.todayEpochDay()))
                                },
                                onOpenPostTestReview = {
                                    navController.navigate(PostTestReviewRoute())
                                },
                                onOpenFormalExamCentre = {
                                    navController.navigate(FormalExamCentreRoute)
                                },
                                onOpenDailySchedule = {
                                    navController.navigate(DailyScheduleRoute)
                                },
                                onOpenCollegeExamPrep = {
                                    navController.navigate(CollegeExamPrepRoute())
                                },
                                onOpenMyWrittenAnswers = {
                                    navController.navigate(MyWrittenAnswersRoute())
                                }
                            )
                        }

                        composable<ProgressWorkspaceRoute> {
                            val vm: HomeViewModel = viewModel(
                                factory = HomeViewModel.Factory(
                                    repository = repository,
                                    dao = container.database.medAsDao(),
                                    learningDao = container.database.learningDao(),
                                    networkMonitor = container.networkConnectivityMonitor
                                )
                            )
                            ProgressWorkspaceScreen(
                                viewModel = vm,
                                onOpenAnalytics = {
                                    navController.navigate(AnalyticsRoute)
                                },
                                onOpenStudyHub = { tabName ->
                                    navController.navigate(StudyHubRoute(initialTab = tabName))
                                },
                                onOpenGuardianSharing = {
                                    navController.navigate(StudentGuardianSharingRoute)
                                },
                                onOpenSettings = {
                                    navController.navigate(SettingsRoute)
                                },
                                onOpenAcademicAdmin = if (adminAccess.isAdmin) {
                                    { navController.navigate(AcademicAdminDashboardRoute) }
                                } else null,
                                onOpenAdminVisualStudio = if (adminAccess.isAdmin) {
                                    { navController.navigate(AdminVisualStudioRoute) }
                                } else null,
                                onOpenAdminNotesStudio = if (adminAccess.isAdmin) {
                                    { navController.navigate(AdminNotesStudioRoute) }
                                } else null,
                                onOpenMedSignAdmin = if (adminAccess.isAdmin) {
                                    { navController.navigate(MedSignAdminRoute) }
                                } else null
                            )
                        }

                        composable<SyllabusRoute> {
                            val vm: SyllabusViewModel = viewModel(
                                factory = SyllabusViewModel.Factory(repository)
                            )
                            Column(modifier = Modifier.fillMaxSize()) {
                                com.example.ui.components.MedAsTopAppBar(
                                    title = "MBBS Syllabus",
                                    subtitle = "Subjects, chapters & coverage",
                                    onNavigateBack = { navController.popBackStack() }
                                )
                                SyllabusScreen(
                                    viewModel = vm,
                                    onOpenSubject = { subjectId ->
                                        navController.navigate(SubjectDetailRoute(subjectId))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        composable<CoverageRoute> {
                            val vm: CoverageViewModel = viewModel(
                                factory = CoverageViewModel.Factory(repository)
                            )
                            Column(modifier = Modifier.fillMaxSize()) {
                                com.example.ui.components.MedAsTopAppBar(
                                    title = "TM Question Bank",
                                    subtitle = "High-yield university coverage",
                                    onNavigateBack = { navController.popBackStack() }
                                )
                                CoverageScreen(
                                    viewModel = vm,
                                    onOpenQuestionBank = { subjectId, highYieldOnly, sourceTab ->
                                        navController.navigate(
                                            QuestionBankRoute(
                                                subjectId = subjectId,
                                                initialHighYieldOnly = highYieldOnly,
                                                initialSourceTab = sourceTab
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        composable<SubjectDetailRoute> { backStackEntry ->
                            val route: SubjectDetailRoute = backStackEntry.toRoute()
                            val vm: SubjectDetailViewModel = viewModel(
                                factory = SubjectDetailViewModel.Factory(
                                    subjectId = route.subjectId,
                                    repository = repository
                                )
                            )
                            SubjectDetailScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenChapter = { chapterId ->
                                    navController.navigate(ChapterDetailRoute(chapterId))
                                },
                                onBrowseSubjectQuestions = { subjectId ->
                                    navController.navigate(
                                        QuestionBankRoute(subjectId = subjectId)
                                    )
                                }
                            )
                        }

                        composable<ChapterDetailRoute> { backStackEntry ->
                            val route: ChapterDetailRoute = backStackEntry.toRoute()
                            val vm: ChapterDetailViewModel = viewModel(
                                factory = ChapterDetailViewModel.Factory(
                                    chapterId = route.chapterId,
                                    repository = repository
                                )
                            )
                            ChapterDetailScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenQuestion = { questionId ->
                                    navController.navigate(QuestionDetailRoute(questionId))
                                }
                            )
                        }

                        composable<QuestionBankRoute> { backStackEntry ->
                            val route: QuestionBankRoute = backStackEntry.toRoute()
                            val vm: QuestionBankViewModel = viewModel(
                                factory = QuestionBankViewModel.Factory(
                                    initialSubjectId = route.subjectId,
                                    initialHighYieldOnly = route.initialHighYieldOnly,
                                    initialSourceTab = route.initialSourceTab,
                                    repository = repository
                                )
                            )
                            QuestionBankScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenQuestion = { questionId ->
                                    navController.navigate(QuestionDetailRoute(questionId))
                                }
                            )
                        }

                        composable<QuestionDetailRoute> { backStackEntry ->
                            val route: QuestionDetailRoute = backStackEntry.toRoute()
                            val vm: QuestionDetailViewModel = viewModel(
                                factory = QuestionDetailViewModel.Factory(
                                    questionId = route.questionId,
                                    repository = repository
                                )
                            )
                            QuestionDetailScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenRelatedQuestion = { relatedId ->
                                    navController.navigate(QuestionDetailRoute(relatedId))
                                },
                                onOpenSmartNote = { qId, initialMarks ->
                                    navController.navigate(
                                        SmartExamNoteRoute(
                                            questionId = qId,
                                            initialMarks = initialMarks
                                        )
                                    )
                                },
                                onWriteHandwrittenAnswer = { qId ->
                                    navController.navigate(MyWrittenAnswersRoute(questionId = qId))
                                }
                            )
                        }

                        composable<SmartExamNoteRoute> { backStackEntry ->
                            val route: SmartExamNoteRoute = backStackEntry.toRoute()
                            val vm: SmartExamNoteViewModel = viewModel(
                                key = "smart_note_${route.questionId}_${route.initialMarks}",
                                factory = SmartExamNoteViewModel.Factory(
                                    questionId = route.questionId,
                                    initialMarks = route.initialMarks,
                                    repository = repository
                                )
                            )
                            SmartExamNoteScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<StudyHubRoute> { backStackEntry ->
                            val route: StudyHubRoute = backStackEntry.toRoute()
                            val vm: StudyHubViewModel = viewModel(
                                factory = StudyHubViewModel.Factory(
                                    initialTabName = route.initialTab,
                                    repository = repository
                                )
                            )
                            Column(modifier = Modifier.fillMaxSize()) {
                                com.example.ui.components.MedAsTopAppBar(
                                    title = "Planner & Flashcards",
                                    subtitle = "Active recall & saved revision book",
                                    onNavigateBack = { navController.popBackStack() }
                                )
                                StudyHubScreen(
                                    viewModel = vm,
                                    onOpenQuestion = { qId ->
                                        navController.navigate(QuestionDetailRoute(qId))
                                    },
                                    onOpenSmartNote = { qId, marks ->
                                        navController.navigate(
                                            SmartExamNoteRoute(
                                                questionId = qId,
                                                initialMarks = marks
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        composable<SettingsRoute> {
                            val vm: SettingsViewModel = viewModel(
                                factory = SettingsViewModel.Factory(repository)
                            )
                            Column(modifier = Modifier.fillMaxSize()) {
                                com.example.ui.components.MedAsTopAppBar(
                                    title = "Settings",
                                    subtitle = "Theme, MBBS year, cloud sync & account",
                                    onNavigateBack = { navController.popBackStack() }
                                )
                                SettingsScreen(
                                    viewModel = vm,
                                    cloudSyncViewModel = cloudSyncViewModel,
                                    signedInEmail = activeUser.email,
                                    signedInDisplayName = activeUser.displayName,
                                    adminAccess = adminAccess,
                                    onOpenMedSignAdmin = { navController.navigate(MedSignAdminRoute) },
                                    onOpenAcademicAdmin = {
                                        rolePrefs.edit().putString("role_${activeUser.uid}", MedAsUserRole.ADMIN.name).apply()
                                        pendingSelectedRole = MedAsUserRole.ADMIN
                                        navController.navigate(AcademicAdminDashboardRoute) {
                                            popUpTo(0) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenGuardianSharing = { navController.navigate(StudentGuardianSharingRoute) },
                                    onOpenAdminParentManagement = { navController.navigate(AdminParentManagementRoute) },
                                    onOpenCollegeExamPrep = { navController.navigate(CollegeExamPrepRoute()) },
                                    onSignOut = {
                                        rolePrefs.edit().remove("role_${activeUser.uid}").apply()
                                        manualSignOutRequested = true
                                        pendingSelectedRole = null
                                        cloudSyncViewModel.signOut(credentialManager = credentialManager)
                                    },
                                    onReopenOnboarding = {
                                        navController.navigate(OnboardingRoute) {
                                            popUpTo<HomeRoute> { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        composable<CollegeExamPrepRoute> { backStackEntry ->
                            val route: CollegeExamPrepRoute = backStackEntry.toRoute()
                            val vm: CollegeExamPrepViewModel = viewModel(
                                factory = CollegeExamPrepViewModel.Factory(
                                    currentUid = activeUser.uid,
                                    studentName = currentPrefs.studentName.ifBlank { activeUser.displayName ?: "MBBS Student" },
                                    initialCollegeId = route.initialCollegeId,
                                    collegeRepo = container.collegeExamRepository,
                                    syllabusRepo = repository
                                )
                            )
                            CollegeExamPrepScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenQuestion = { qId ->
                                    navController.navigate(QuestionDetailRoute(qId))
                                },
                                onWriteHandwrittenAnswer = { qId, examId, colId ->
                                    navController.navigate(
                                        MyWrittenAnswersRoute(
                                            questionId = qId,
                                            examId = examId,
                                            collegeId = colId
                                        )
                                    )
                                },
                                onOpenMyWrittenAnswers = { colId ->
                                    navController.navigate(MyWrittenAnswersRoute(collegeId = colId))
                                }
                            )
                        }

                        composable<MyWrittenAnswersRoute> { backStackEntry ->
                            val route: MyWrittenAnswersRoute = backStackEntry.toRoute()
                            val vm: MyWrittenAnswersViewModel = viewModel(
                                factory = MyWrittenAnswersViewModel.Factory(
                                    currentUid = activeUser.uid,
                                    initialQuestionId = route.questionId,
                                    initialExamId = route.examId,
                                    initialCollegeId = route.collegeId,
                                    collegeRepo = container.collegeExamRepository,
                                    writtenRepo = container.handwrittenAnswerRepository,
                                    syllabusRepo = repository,
                                    aiEvaluator = container.handwrittenAiEvaluator
                                )
                            )
                            MyWrittenAnswersScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenResult = { cId, subId ->
                                    navController.navigate(WrittenAnswerResultRoute(collegeId = cId, submissionId = subId))
                                }
                            )
                        }

                        composable<WrittenAnswerResultRoute> { backStackEntry ->
                            val route: WrittenAnswerResultRoute = backStackEntry.toRoute()
                            val vm: MyWrittenAnswersViewModel = viewModel(
                                factory = MyWrittenAnswersViewModel.Factory(
                                    currentUid = activeUser.uid,
                                    initialQuestionId = null,
                                    initialExamId = null,
                                    initialCollegeId = route.collegeId,
                                    collegeRepo = container.collegeExamRepository,
                                    writtenRepo = container.handwrittenAnswerRepository,
                                    syllabusRepo = repository,
                                    aiEvaluator = container.handwrittenAiEvaluator
                                )
                            )
                            WrittenAnswerResultScreen(
                                collegeId = route.collegeId,
                                submissionId = route.submissionId,
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<MedSignAdminRoute> {
                            val vm: MedSignAdminViewModel = viewModel(
                                factory = MedSignAdminViewModel.Factory(
                                    currentUid = activeUser.uid,
                                    collegeRepo = container.collegeExamRepository,
                                    writtenRepo = container.handwrittenAnswerRepository,
                                    syllabusRepo = repository,
                                    syllabusParser = container.syllabusImportParser
                                )
                            )
                            MedSignAdminScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        addUpgradeFeatureRoutes(
                            navController = navController,
                            container = container,
                            cloudSyncViewModel = cloudSyncViewModel,
                            isSyncing = syncSummary.isSyncing,
                            activeUserUid = activeUser.uid,
                            activeUserName = if (isParentSession) {
                                activeUser.displayName?.takeIf { it.isNotBlank() } ?: "Parent / Guardian"
                            } else {
                                currentPrefs.studentName.ifBlank { activeUser.displayName ?: "MED SIGN User" }
                            },
                            activeUserEmail = activeUser.email.orEmpty(),
                            activeUserPhone = activeUser.phoneNumber.orEmpty(),
                            isContactVerified = activeUser.isEmailVerified || !activeUser.phoneNumber.isNullOrBlank(),
                            isStandaloneParentSession = isParentSession,
                            isStandaloneAdminSession = isAdminSession,
                            onOpenMedSignCollegeAdmin = { navController.navigate(MedSignAdminRoute) },
                            onSwitchToStudentView = if (isAdminSession) {
                                {
                                    rolePrefs.edit().putString("role_${activeUser.uid}", MedAsUserRole.STUDENT.name).apply()
                                    pendingSelectedRole = MedAsUserRole.STUDENT
                                    navController.navigate(HomeRoute) {
                                        popUpTo(0) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            } else null,
                            onSignOut = {
                                rolePrefs.edit().remove("role_${activeUser.uid}").apply()
                                manualSignOutRequested = true
                                pendingSelectedRole = null
                                cloudSyncViewModel.signOut(credentialManager = credentialManager)
                            }
                        )
                    }
                }
            }
        }
        }
    }
}
