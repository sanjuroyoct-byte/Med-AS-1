package com.example.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.domain.model.ThemeMode
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.CloudSyncViewModel
import com.example.ui.components.LoadingStateView
import com.example.ui.coverage.CoverageScreen
import com.example.ui.coverage.CoverageViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.navigation.ChapterDetailRoute
import com.example.ui.navigation.CoverageRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.OnboardingRoute
import com.example.ui.navigation.QuestionBankRoute
import com.example.ui.navigation.QuestionDetailRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SmartExamNoteRoute
import com.example.ui.navigation.StudyHubRoute
import com.example.ui.navigation.SubjectDetailRoute
import com.example.ui.navigation.SyllabusRoute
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private data class TopLevelDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: Any,
    val testTag: String
)

@Composable
fun MedAsApp(container: AppContainer) {
    val repository = container.syllabusRepository
    val prefsState by repository.studentPreferences.collectAsStateWithLifecycle(initialValue = null)
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val currentPrefs = prefsState
    val darkTheme = when (currentPrefs?.themeMode ?: ThemeMode.SYSTEM) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MedASTheme(darkTheme = darkTheme) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) { CredentialManager.create(context) }
        var isAutoSigningIn by remember { mutableStateOf(false) }
        var manualSignOutRequested by remember { mutableStateOf(false) }

        LaunchedEffect(currentUser?.uid, manualSignOutRequested) {
            if (currentUser == null && !manualSignOutRequested) {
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
                onAuthSuccess = { manualSignOutRequested = false }
            )
            return@MedASTheme
        }

        if (currentPrefs == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                LoadingStateView(label = "Initializing Med AS...")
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
                            cloudRepository = CloudSyncRepository(db),
                            syllabusRepository = repository,
                            dao = container.database.medAsDao(),
                            prefsStore = container.preferencesDataStore,
                            currentUserId = activeUser.uid
                        )
                    }
                }
            )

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
                labelRes = R.string.nav_syllabus,
                selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
                unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook,
                route = SyllabusRoute,
                testTag = "nav_syllabus"
            ),
            TopLevelDestination(
                labelRes = R.string.nav_coverage,
                selectedIcon = Icons.Filled.Analytics,
                unselectedIcon = Icons.Outlined.Analytics,
                route = CoverageRoute,
                testTag = "nav_coverage"
            ),
            TopLevelDestination(
                labelRes = R.string.nav_study,
                selectedIcon = Icons.Filled.AutoStories,
                unselectedIcon = Icons.Outlined.AutoStories,
                route = StudyHubRoute(),
                testTag = "nav_study"
            ),
            TopLevelDestination(
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                route = SettingsRoute,
                testTag = "nav_settings"
            )
        )

        val showTopLevelChrome = currentDestination?.let { dest ->
            dest.hasRoute<HomeRoute>() ||
                dest.hasRoute<SyllabusRoute>() ||
                dest.hasRoute<CoverageRoute>() ||
                dest.hasRoute<StudyHubRoute>() ||
                dest.hasRoute<SettingsRoute>()
        } ?: false

        val startDestination: Any = if (currentPrefs.onboardingCompleted) {
            HomeRoute
        } else {
            OnboardingRoute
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
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topLevelDestinations.forEach { item ->
                                val selected = when (item.route) {
                                    is HomeRoute -> currentDestination.hasRoute<HomeRoute>()
                                    is SyllabusRoute -> currentDestination.hasRoute<SyllabusRoute>()
                                    is CoverageRoute -> currentDestination.hasRoute<CoverageRoute>()
                                    is StudyHubRoute -> currentDestination.hasRoute<StudyHubRoute>()
                                    is SettingsRoute -> currentDestination.hasRoute<SettingsRoute>()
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
                                    label = { Text(stringResource(id = item.labelRes)) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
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
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topLevelDestinations.forEach { item ->
                                val selected = when (item.route) {
                                    is HomeRoute -> currentDestination.hasRoute<HomeRoute>()
                                    is SyllabusRoute -> currentDestination.hasRoute<SyllabusRoute>()
                                    is CoverageRoute -> currentDestination.hasRoute<CoverageRoute>()
                                    is StudyHubRoute -> currentDestination.hasRoute<StudyHubRoute>()
                                    is SettingsRoute -> currentDestination.hasRoute<SettingsRoute>()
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
                                    label = { Text(stringResource(id = item.labelRes)) },
                                    modifier = Modifier.testTag("${item.testTag}_rail")
                                )
                            }
                        }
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
                                factory = HomeViewModel.Factory(repository)
                            )
                            HomeScreen(
                                viewModel = vm,
                                onOpenSubject = { subjectId ->
                                    navController.navigate(SubjectDetailRoute(subjectId))
                                },
                                onNavigateToSyllabus = { navigateTopLevel(SyllabusRoute) },
                                onNavigateToCoverage = { navigateTopLevel(CoverageRoute) },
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
                                onNavigateToSettings = { navigateTopLevel(SettingsRoute) }
                            )
                        }

                        composable<SyllabusRoute> {
                            val vm: SyllabusViewModel = viewModel(
                                factory = SyllabusViewModel.Factory(repository)
                            )
                            SyllabusScreen(
                                viewModel = vm,
                                onOpenSubject = { subjectId ->
                                    navController.navigate(SubjectDetailRoute(subjectId))
                                }
                            )
                        }

                        composable<CoverageRoute> {
                            val vm: CoverageViewModel = viewModel(
                                factory = CoverageViewModel.Factory(repository)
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
                                }
                            )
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
                                }
                            )
                        }

                        composable<SmartExamNoteRoute> { backStackEntry ->
                            val route: SmartExamNoteRoute = backStackEntry.toRoute()
                            val vm: SmartExamNoteViewModel = viewModel(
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
                                }
                            )
                        }

                        composable<SettingsRoute> {
                            val vm: SettingsViewModel = viewModel(
                                factory = SettingsViewModel.Factory(repository)
                            )
                            SettingsScreen(
                                viewModel = vm,
                                cloudSyncViewModel = cloudSyncViewModel,
                                signedInEmail = activeUser.email,
                                signedInDisplayName = activeUser.displayName,
                                onSignOut = {
                                    manualSignOutRequested = true
                                    cloudSyncViewModel.signOut(credentialManager = credentialManager)
                                },
                                onReopenOnboarding = {
                                    navController.navigate(OnboardingRoute) {
                                        popUpTo<HomeRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
