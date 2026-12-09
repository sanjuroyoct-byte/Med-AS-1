package com.example.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.analytics.RecommendationTarget
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.ModuleActionCard
import com.example.ui.components.OnlineConnectivityBadge
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.SubjectCard
import com.example.ui.theme.LocalMedAsColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSubject: (String) -> Unit,
    onNavigateToSyllabus: () -> Unit,
    onNavigateToCoverage: () -> Unit,
    onOpenQuestionBank: (subjectId: String?, highYieldOnly: Boolean) -> Unit,
    onOpenStudyHub: (tabName: String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenCollegeExamPrep: () -> Unit = {},
    onOpenMyWrittenAnswers: () -> Unit = {},
    onOpenAnalytics: () -> Unit = {},
    onOpenNeetPg: () -> Unit = {},
    onOpenClinicalCases: () -> Unit = {},
    onOpenSpotters: () -> Unit = {},
    onOpenPharmacology: () -> Unit = {},
    onOpenOfflineDownloads: () -> Unit = {},
    onOpenMedSignAdmin: (() -> Unit)? = null,
    onOpenDailySchedule: () -> Unit = {},
    onOpenDailyTheoryTest: () -> Unit = {},
    onOpenFormalExamCentre: () -> Unit = {},
    onOpenAcademicAdmin: (() -> Unit)? = null,
    onOpenGuardianSharing: () -> Unit = {},
    onOpenApprovedNotesStudio: () -> Unit = {},
    onOpenAdminNotesStudio: (() -> Unit)? = null,
    onOpenPostTestReview: () -> Unit = {},
    onOpenVisualLearningStudio: () -> Unit = {},
    onOpenAdminVisualStudio: (() -> Unit)? = null,
    onOpenQuestionChecklist: () -> Unit = {},
    isSyncing: Boolean = false,
    onManualSync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extColors = LocalMedAsColors.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (val uiState = state) {
            is UiState.Loading -> {
                LoadingStateView(modifier = Modifier.align(Alignment.Center))
            }

            is UiState.Error -> {
                ErrorStateView(
                    message = uiState.message,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .padding(20.dp)
                )
            }

            is UiState.Success -> {
                val data = uiState.data
                val greetingName = data.preferences.studentName.ifBlank { "MBBS Student" }

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 860.dp)
                        .fillMaxSize()
                        .testTag("home_dashboard_list"),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Calm Flagship Header + Connectivity & Theme Switcher
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                com.example.ui.components.MedSignLogoMark(size = 42.dp)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Hello, $greetingName",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = data.activeYear?.title ?: "MBBS",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (data.preferences.universityName.isNotBlank()) {
                                            Text(
                                                text = "• ${data.preferences.universityName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OnlineConnectivityBadge(
                                    isOnline = data.isOnline,
                                    isSyncing = isSyncing,
                                    onClick = onManualSync
                                )
                                IconButton(
                                    onClick = { viewModel.toggleQuickTheme(data.preferences.themeMode) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_theme_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Brightness4,
                                        contentDescription = "Switch Pearl Light / Midnight Dark theme",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Academic Readiness Hero Ring Card
                    item {
                        HeroReadinessCard(
                            data = data,
                            onOpenAnalytics = onOpenAnalytics
                        )
                    }

                    // Today's Core 4-Card Study Loop (Calm 2x2 Grid — Zero Clutter)
                    item {
                        SectionHeaderRow(
                            title = "Today's Focus",
                            subtitle = "Your daily study, visual revision & theory test loop"
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ModuleActionCard(
                                    title = "Visual Studio",
                                    subtitle = "3rd MBBS diagrams, flowcharts & recall",
                                    icon = Icons.Filled.Visibility,
                                    accentColor = extColors.chartTeal,
                                    onClick = onOpenVisualLearningStudio,
                                    testTag = "home_visual_learning_studio_card",
                                    modifier = Modifier.weight(1f)
                                )
                                ModuleActionCard(
                                    title = "Daily Schedule",
                                    subtitle = "Assigned topics & daily unlock",
                                    icon = Icons.Filled.CalendarMonth,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onClick = onOpenDailySchedule,
                                    testTag = "home_daily_schedule_card",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ModuleActionCard(
                                    title = "Daily Theory Test",
                                    subtitle = "Topic-locked MBBS theory exam",
                                    icon = Icons.Filled.Assignment,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onClick = onOpenDailyTheoryTest,
                                    testTag = "home_daily_theory_test_card",
                                    modifier = Modifier.weight(1f)
                                )
                                ModuleActionCard(
                                    title = "Post-Test Review",
                                    subtitle = "Mistakes & full-marks model answers",
                                    icon = Icons.Filled.FactCheck,
                                    accentColor = extColors.chartTeal,
                                    onClick = onOpenPostTestReview,
                                    testTag = "home_post_test_review_card",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            ModuleActionCard(
                                title = "Question Preparation Checklist",
                                subtitle = "TIMES MEDICO 360-question tracker (ENT, PSM, Ophthalmology & FMT) synced to Firebase",
                                icon = Icons.Filled.Checklist,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = onOpenQuestionChecklist,
                                testTag = "home_question_checklist_card",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Admin Quick Row (only shown when signed in as verified Admin)
                    if (onOpenAcademicAdmin != null) {
                        item {
                            SectionHeaderRow(
                                title = "Administrator Quick Access",
                                subtitle = "Faculty schedules, paper evaluation & diagram review"
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ModuleActionCard(
                                    title = "Academic Admin",
                                    subtitle = "Schedules, exams & AI approvals",
                                    icon = Icons.Filled.AdminPanelSettings,
                                    accentColor = extColors.chartAmber,
                                    onClick = onOpenAcademicAdmin,
                                    testTag = "home_academic_admin_card",
                                    modifier = Modifier.weight(1f)
                                )
                                if (onOpenAdminVisualStudio != null) {
                                    ModuleActionCard(
                                        title = "Visual Admin",
                                        subtitle = "Upload diagrams & edit labels",
                                        icon = Icons.Filled.Visibility,
                                        accentColor = extColors.chartTeal,
                                        onClick = onOpenAdminVisualStudio,
                                        testTag = "home_admin_visual_studio_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Focused Smart Recommendations (Compact)
                    if (data.analytics.recommendations.isNotEmpty()) {
                        item {
                            PersonalizedRecommendationsCard(
                                recommendations = data.analytics.recommendations.take(2),
                                onRecommendationClick = { rec ->
                                    when (rec.target) {
                                        RecommendationTarget.FLASHCARDS -> onOpenStudyHub("FLASHCARDS")
                                        RecommendationTarget.PLANNER -> onOpenStudyHub("PLANNER")
                                        RecommendationTarget.HIGH_YIELD_QBANK -> onOpenQuestionBank(rec.subjectId, true)
                                        RecommendationTarget.NEET_PG -> onOpenNeetPg()
                                        RecommendationTarget.CLINICAL_CASES -> onOpenClinicalCases()
                                        RecommendationTarget.SPOTTERS -> onOpenSpotters()
                                        RecommendationTarget.PHARMACOLOGY -> onOpenPharmacology()
                                        RecommendationTarget.OFFLINE_PACKS -> onOpenOfflineDownloads()
                                    }
                                }
                            )
                        }
                    }

                    // Active Academic Year Switcher + Subject Cards
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${data.activeYear?.title ?: "Active"} Subjects",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                OutlinedButton(
                                    onClick = onNavigateToSyllabus,
                                    modifier = Modifier.testTag("home_browse_syllabus_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Syllabus")
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                data.academicYears.forEach { year ->
                                    FilterChip(
                                        selected = year.id == data.preferences.activeYearId,
                                        onClick = { viewModel.switchActiveYear(year.id) },
                                        label = {
                                            Text(
                                                if (year.isTmPrioritized) "${year.shortLabel} ★" else year.shortLabel
                                            )
                                        },
                                        modifier = Modifier.testTag("home_year_chip_${year.id}")
                                    )
                                }
                            }
                        }
                    }

                    if (data.activeSubjects.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No Subjects Configured",
                                message = "Open Syllabus to add subjects and chapters for this academic year.",
                                actionLabel = "Open Syllabus",
                                onAction = onNavigateToSyllabus
                            )
                        }
                    } else {
                        items(data.activeSubjects, key = { it.id }) { subject ->
                            SubjectCard(
                                subject = subject,
                                onClick = { onOpenSubject(subject.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}
