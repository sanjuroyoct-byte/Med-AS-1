package com.example.ui

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.example.di.AppContainer
import com.example.ui.analytics.AnalyticsScreen
import com.example.ui.analytics.AnalyticsViewModel
import com.example.ui.auth.CloudSyncViewModel
import com.example.ui.clinical.ClinicalCasesScreen
import com.example.ui.clinical.ClinicalCasesViewModel
import com.example.ui.navigation.AnalyticsRoute
import com.example.ui.navigation.ClinicalCasesRoute
import com.example.ui.navigation.MedicalSpottersRoute
import com.example.ui.navigation.NeetPgRoute
import com.example.ui.navigation.OfflineDownloadsRoute
import com.example.ui.navigation.PharmacologyRoute
import com.example.ui.neetpg.NeetPgScreen
import com.example.ui.neetpg.NeetPgViewModel
import com.example.ui.offline.OfflineDownloadsScreen
import com.example.ui.offline.OfflineDownloadsViewModel
import com.example.ui.pharma.PharmacologyScreen
import com.example.ui.pharma.PharmacologyViewModel
import com.example.ui.spotters.MedicalSpottersScreen
import com.example.ui.spotters.MedicalSpottersViewModel

fun NavGraphBuilder.addUpgradeFeatureRoutes(
    navController: NavHostController,
    container: AppContainer,
    cloudSyncViewModel: CloudSyncViewModel,
    isSyncing: Boolean
) {
    val repository = container.syllabusRepository
    val dao = container.database.medAsDao()
    val learningDao = container.database.learningDao()

    composable<AnalyticsRoute> {
        val vm: AnalyticsViewModel = viewModel(
            factory = AnalyticsViewModel.Factory(
                repository = repository,
                dao = dao,
                learningDao = learningDao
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
}
