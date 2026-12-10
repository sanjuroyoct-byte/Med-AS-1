package com.example.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.di.AppContainer
import com.example.ui.academicadmin.AcademicAdminDashboardScreen
import com.example.ui.academicadmin.AcademicAdminViewModel
import com.example.ui.academicadmin.AdminEvaluationReviewScreen
import com.example.ui.analytics.AnalyticsScreen
import com.example.ui.analytics.AnalyticsViewModel
import com.example.ui.auth.CloudSyncViewModel
import com.example.ui.clinical.ClinicalCasesScreen
import com.example.ui.clinical.ClinicalCasesViewModel
import com.example.ui.dailytest.DailyTheoryTestScreen
import com.example.ui.dailytest.DailyTheoryTestViewModel
import com.example.ui.formalexam.FormalExamCentreScreen
import com.example.ui.formalexam.FormalExamCentreViewModel
import com.example.domain.model.ParentAuthProvider
import com.example.ui.navigation.AcademicAdminDashboardRoute
import com.example.ui.navigation.AdminEvaluationReviewRoute
import com.example.ui.navigation.AdminNotesStudioRoute
import com.example.ui.navigation.AdminParentManagementRoute
import com.example.ui.navigation.AnalyticsRoute
import com.example.ui.navigation.ClinicalCasesRoute
import com.example.ui.navigation.DailyScheduleRoute
import com.example.ui.navigation.DailyTheoryTestRoute
import com.example.ui.navigation.FormalExamCentreRoute
import com.example.ui.navigation.MedicalSpottersRoute
import com.example.ui.navigation.NeetPgRoute
import com.example.ui.navigation.OfflineDownloadsRoute
import com.example.ui.navigation.ParentPortalRoute
import com.example.ui.navigation.PharmacologyRoute
import com.example.ui.navigation.PostTestReviewRoute
import com.example.ui.navigation.StudentGuardianSharingRoute
import com.example.ui.navigation.StudentTopicStudyRoute
import com.example.ui.neetpg.NeetPgScreen
import com.example.ui.neetpg.NeetPgViewModel
import com.example.ui.notesstudio.AdminNotesStudioScreen
import com.example.ui.notesstudio.AdminNotesStudioViewModel
import com.example.ui.notesstudio.StudentTopicStudyScreen
import com.example.ui.notesstudio.StudentTopicStudyViewModel
import com.example.ui.offline.OfflineDownloadsScreen
import com.example.ui.offline.OfflineDownloadsViewModel
import com.example.ui.parent.AdminParentManagementScreen
import com.example.ui.parent.AdminParentManagementViewModel
import com.example.ui.parent.ParentPortalScreen
import com.example.ui.parent.ParentPortalViewModel
import com.example.ui.parent.StudentGuardianTransparencyScreen
import com.example.ui.pharma.PharmacologyScreen
import com.example.ui.pharma.PharmacologyViewModel
import com.example.ui.posttest.PostTestReviewScreen
import com.example.ui.posttest.PostTestReviewViewModel
import com.example.ui.schedule.DailyScheduleScreen
import com.example.ui.schedule.DailyScheduleViewModel
import com.example.ui.checklist.QuestionChecklistScreen
import com.example.ui.checklist.QuestionChecklistViewModel
import com.example.ui.navigation.AdminVisualStudioRoute
import com.example.ui.navigation.QuestionChecklistRoute
import com.example.ui.navigation.VisualLearningStudioRoute
import com.example.ui.spotters.MedicalSpottersScreen
import com.example.ui.spotters.MedicalSpottersViewModel
import com.example.ui.visualstudio.AdminVisualStudioScreen
import com.example.ui.visualstudio.VisualLearningStudioScreen
import com.example.ui.visualstudio.VisualLearningStudioViewModel

fun NavGraphBuilder.addUpgradeFeatureRoutes(
    navController: NavHostController,
    container: AppContainer,
    cloudSyncViewModel: CloudSyncViewModel,
    isSyncing: Boolean,
    activeUserUid: String,
    activeUserName: String,
    activeUserEmail: String,
    activeUserPhone: String,
    isContactVerified: Boolean,
    isStandaloneParentSession: Boolean = false,
    isStandaloneAdminSession: Boolean = false,
    onOpenMedSignCollegeAdmin: () -> Unit = {},
    onSwitchToStudentView: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val repository = container.syllabusRepository
    val dao = container.database.medAsDao()
    val learningDao = container.database.learningDao()
    val academicDao = container.database.academicAssessmentDao()

    composable<AnalyticsRoute> {
        val vm: AnalyticsViewModel = viewModel(
            factory = AnalyticsViewModel.Factory(
                repository = repository,
                dao = dao,
                learningDao = learningDao,
                academicDao = academicDao
            )
        )
        AnalyticsScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<NeetPgRoute> {
        val vm: NeetPgViewModel = viewModel(
            factory = NeetPgViewModel.Factory(learningDao)
        )
        NeetPgScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<ClinicalCasesRoute> {
        val vm: ClinicalCasesViewModel = viewModel(
            factory = ClinicalCasesViewModel.Factory(learningDao)
        )
        ClinicalCasesScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<MedicalSpottersRoute> {
        val vm: MedicalSpottersViewModel = viewModel(
            factory = MedicalSpottersViewModel.Factory(learningDao)
        )
        MedicalSpottersScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<PharmacologyRoute> {
        val vm: PharmacologyViewModel = viewModel(
            factory = PharmacologyViewModel.Factory(learningDao)
        )
        PharmacologyScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<OfflineDownloadsRoute> {
        val vm: OfflineDownloadsViewModel = viewModel(
            factory = OfflineDownloadsViewModel.Factory(
                syllabusRepository = repository,
                offlineRepository = container.offlinePackRepository,
                learningDao = learningDao,
                networkMonitor = container.networkConnectivityMonitor
            )
        )
        OfflineDownloadsScreen(
            viewModel = vm,
            isSyncing = isSyncing,
            onManualSync = { cloudSyncViewModel.syncNow() },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<DailyScheduleRoute> {
        val vm: DailyScheduleViewModel = viewModel(
            factory = DailyScheduleViewModel.Factory(
                repo = container.academicManagementRepository,
                collegeRepo = container.collegeExamRepository,
                reviewRepo = container.parentDailyReviewRepository,
                notesStudioRepo = container.aiNotesStudioRepository,
                syllabusRepo = repository,
                medAsDao = dao,
                checklistRepo = container.questionChecklistRepository
            )
        )
        DailyScheduleScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() },
            onOpenDailyTheoryTest = { epochDay ->
                navController.navigate(DailyTheoryTestRoute(epochDay))
            },
            onOpenAdminConsole = {
                navController.navigate(AcademicAdminDashboardRoute)
            },
            onOpenTopicStudyMaterial = { scheduleTopicId, topicTitle ->
                navController.navigate(StudentTopicStudyRoute(scheduleTopicId = scheduleTopicId, topicTitle = topicTitle))
            }
        )
    }

    composable<DailyTheoryTestRoute> { backStackEntry ->
        val route: DailyTheoryTestRoute = backStackEntry.toRoute()
        val vm: DailyTheoryTestViewModel = viewModel(
            factory = DailyTheoryTestViewModel.Factory(
                epochDay = route.epochDay,
                repo = container.academicManagementRepository,
                collegeRepo = container.collegeExamRepository
            )
        )
        DailyTheoryTestScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() },
            onOpenDailySchedule = {
                navController.navigate(DailyScheduleRoute) {
                    launchSingleTop = true
                }
            },
            onOpenAdminReview = { submissionId ->
                navController.navigate(AdminEvaluationReviewRoute(submissionId))
            },
            onOpenPostTestReview = { submissionId ->
                navController.navigate(PostTestReviewRoute(initialSubmissionId = submissionId))
            }
        )
    }

    composable<FormalExamCentreRoute> {
        val vm: FormalExamCentreViewModel = viewModel(
            factory = FormalExamCentreViewModel.Factory(
                repo = container.academicManagementRepository,
                collegeRepo = container.collegeExamRepository
            )
        )
        FormalExamCentreScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() },
            onOpenAdminConsole = {
                navController.navigate(AcademicAdminDashboardRoute)
            },
            onOpenAdminReview = { submissionId ->
                navController.navigate(AdminEvaluationReviewRoute(submissionId))
            },
            onOpenPostTestReview = { submissionId ->
                navController.navigate(PostTestReviewRoute(initialSubmissionId = submissionId))
            }
        )
    }

    composable<AcademicAdminDashboardRoute> {
        val vm: AcademicAdminViewModel = viewModel(
            factory = AcademicAdminViewModel.Factory(
                repo = container.academicManagementRepository,
                collegeRepo = container.collegeExamRepository,
                aiEvaluator = container.strictTheoryAiEvaluator,
                postTestRepo = container.postTestReviewRepository,
                parentRepo = container.parentMonitoringRepository
            )
        )
        AcademicAdminDashboardScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() },
            onOpenDailySchedule = {
                navController.navigate(DailyScheduleRoute)
            },
            onOpenEvaluationReview = { submissionId ->
                navController.navigate(AdminEvaluationReviewRoute(submissionId))
            },
            onOpenParentManagement = {
                navController.navigate(AdminParentManagementRoute)
            },
            onOpenAiNotesStudio = {
                navController.navigate(AdminNotesStudioRoute)
            },
            onOpenVisualLearningStudioAdmin = {
                navController.navigate(AdminVisualStudioRoute)
            },
            onOpenMedSignCollegeAdmin = onOpenMedSignCollegeAdmin,
            isStandaloneAdminSession = isStandaloneAdminSession,
            onSwitchToStudentView = onSwitchToStudentView,
            onSignOut = onSignOut
        )
    }

    composable<AdminEvaluationReviewRoute> { backStackEntry ->
        val route: AdminEvaluationReviewRoute = backStackEntry.toRoute()
        val vm: AcademicAdminViewModel = viewModel(
            factory = AcademicAdminViewModel.Factory(
                repo = container.academicManagementRepository,
                collegeRepo = container.collegeExamRepository,
                aiEvaluator = container.strictTheoryAiEvaluator,
                postTestRepo = container.postTestReviewRepository,
                parentRepo = container.parentMonitoringRepository
            )
        )
        AdminEvaluationReviewScreen(
            submissionId = route.submissionId,
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<ParentPortalRoute> {
        if (!isStandaloneParentSession) {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
            return@composable
        }
        val provider = when {
            activeUserPhone.isNotBlank() && activeUserEmail.isBlank() -> ParentAuthProvider.PHONE
            activeUserEmail.isNotBlank() -> ParentAuthProvider.EMAIL
            else -> ParentAuthProvider.GOOGLE
        }
        val vm: ParentPortalViewModel = viewModel(
            key = "parent_portal_$activeUserUid",
            factory = ParentPortalViewModel.Factory(
                parentUid = activeUserUid,
                parentDisplayName = activeUserName,
                parentEmail = activeUserEmail,
                parentPhone = activeUserPhone,
                isContactVerified = isContactVerified,
                authProvider = provider,
                repository = container.parentMonitoringRepository,
                reviewRepository = container.parentDailyReviewRepository,
                academicRepository = container.academicManagementRepository
            )
        )
        ParentPortalScreen(
            viewModel = vm,
            onNavigateBack = null,
            onSignOut = onSignOut,
            onOpenPostTestReview = { childUid, submissionId ->
                navController.navigate(
                    PostTestReviewRoute(
                        initialSubmissionId = submissionId,
                        studentUid = childUid,
                        isParentReadOnly = true,
                        parentUid = activeUserUid
                    )
                )
            }
        )
    }

    composable<AdminParentManagementRoute> {
        val vm: AdminParentManagementViewModel = viewModel(
            key = "admin_parent_mgmt_$activeUserUid",
            factory = AdminParentManagementViewModel.Factory(
                adminUid = activeUserUid,
                adminName = activeUserName,
                adminEmail = activeUserEmail,
                repository = container.parentMonitoringRepository,
                reviewRepository = container.parentDailyReviewRepository,
                collegeRepo = container.collegeExamRepository
            )
        )
        AdminParentManagementScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<StudentGuardianSharingRoute> {
        StudentGuardianTransparencyScreen(
            studentUid = activeUserUid,
            studentName = activeUserName,
            repository = container.parentMonitoringRepository,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<AdminNotesStudioRoute> {
        val vm: AdminNotesStudioViewModel = viewModel(
            key = "admin_notes_studio_$activeUserUid",
            factory = AdminNotesStudioViewModel.Factory(
                adminUid = activeUserUid,
                adminName = activeUserName,
                repo = container.aiNotesStudioRepository,
                medAsDao = dao,
                academicRepo = container.academicManagementRepository,
                collegeRepo = container.collegeExamRepository
            )
        )
        AdminNotesStudioScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<StudentTopicStudyRoute> { backStackEntry ->
        val route: StudentTopicStudyRoute = backStackEntry.toRoute()
        val vm: StudentTopicStudyViewModel = viewModel(
            key = "student_topic_study_${route.scheduleTopicId ?: "all"}_$activeUserUid",
            factory = StudentTopicStudyViewModel.Factory(
                studentUid = activeUserUid,
                scheduleTopicIdFilter = route.scheduleTopicId,
                initialTopicTitle = route.topicTitle,
                repo = container.aiNotesStudioRepository
            )
        )
        StudentTopicStudyScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<PostTestReviewRoute> { backStackEntry ->
        val route: PostTestReviewRoute = backStackEntry.toRoute()
        val resolvedStudentUid = route.studentUid?.takeIf { it.isNotBlank() } ?: activeUserUid
        val resolvedParentUid = if (route.isParentReadOnly) {
            route.parentUid?.takeIf { it.isNotBlank() } ?: activeUserUid
        } else null
        val vm: PostTestReviewViewModel = viewModel(
            key = "post_test_review_${resolvedStudentUid}_${route.isParentReadOnly}_${route.initialSubmissionId ?: "latest"}",
            factory = PostTestReviewViewModel.provideFactory(
                repository = container.postTestReviewRepository,
                studentUid = resolvedStudentUid,
                isParentReadOnly = route.isParentReadOnly,
                parentUid = resolvedParentUid,
                initialSubmissionId = route.initialSubmissionId
            )
        )
        PostTestReviewScreen(
            viewModel = vm,
            onBack = { navController.popBackStack() }
        )
    }

    composable<VisualLearningStudioRoute> { backStackEntry ->
        val route: VisualLearningStudioRoute = backStackEntry.toRoute()
        val vm: VisualLearningStudioViewModel = viewModel(
            key = "visual_learning_studio_${route.initialSubjectId ?: "all"}_${route.initialPackageId ?: "catalog"}_$activeUserUid",
            factory = VisualLearningStudioViewModel.Factory(
                currentUid = activeUserUid,
                initialSubjectId = route.initialSubjectId,
                initialPackageId = route.initialPackageId,
                isAdminMode = false,
                repository = container.visualStudioRepository,
                collegeRepo = container.collegeExamRepository
            )
        )
        VisualLearningStudioScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() },
            onOpenAdminVisualStudio = {
                navController.navigate(AdminVisualStudioRoute)
            }
        )
    }

    composable<AdminVisualStudioRoute> {
        val vm: VisualLearningStudioViewModel = viewModel(
            key = "admin_visual_studio_$activeUserUid",
            factory = VisualLearningStudioViewModel.Factory(
                currentUid = activeUserUid,
                initialSubjectId = null,
                initialPackageId = null,
                isAdminMode = true,
                repository = container.visualStudioRepository,
                collegeRepo = container.collegeExamRepository
            )
        )
        AdminVisualStudioScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable<QuestionChecklistRoute> {
        val vm: QuestionChecklistViewModel = viewModel(
            key = "question_checklist_$activeUserUid",
            factory = QuestionChecklistViewModel.Factory(
                studentUid = activeUserUid,
                repository = container.questionChecklistRepository,
                academicRepo = container.academicManagementRepository
            )
        )
        QuestionChecklistScreen(
            viewModel = vm,
            onNavigateBack = { navController.popBackStack() }
        )
    }
}

