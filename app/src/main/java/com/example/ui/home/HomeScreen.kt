package com.example.ui.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SubjectCard
import com.example.ui.components.SubjectPerformanceBarChart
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
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Personalized Academic Header + Connectivity & Theme Controls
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
                                        text = com.example.ui.components.MedSignBrand.OFFICIAL_NAME,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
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
                                        contentDescription = "Cycle theme (${data.preferences.themeMode.label})",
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

                    // Key Study Metrics Row (Daily Target + Pending Revisions)
                    item {
                        val todayHours = data.analytics.todayStudiedMinutes / 60
                        val todayMins = data.analytics.todayStudiedMinutes % 60
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatMetricCard(
                                label = "Daily Study Target",
                                value = "${todayHours}h ${todayMins}m / ${data.preferences.dailyTargetHours}h",
                                subtitle = "${data.stage4Summary.todayPendingTasks} planner tasks due",
                                icon = Icons.Filled.Schedule,
                                accentColor = extColors.chartTeal,
                                onClick = { onOpenStudyHub("PLANNER") },
                                testTag = "home_daily_target_card",
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                label = "Pending Revisions",
                                value = "${data.stage4Summary.dueFlashcards} Cards",
                                subtitle = "${data.stage4Summary.revisionBookCount} saved in Revision Book",
                                icon = Icons.Filled.Style,
                                accentColor = extColors.chartAmber,
                                onClick = { onOpenStudyHub("FLASHCARDS") },
                                testTag = "home_pending_revisions_card",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Official Academic Schedule & Examinations Suite
                    item {
                        SectionHeaderRow(
                            title = "Academic Schedule & Examinations",
                            subtitle = "Daily MBBS schedule, unlocked theory tests & formal examination centre"
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ModuleActionCard(
                                    title = "Visual Learning Studio",
                                    subtitle = "3rd MBBS diagrams, flowcharts, tables & recall",
                                    icon = Icons.Filled.Visibility,
                                    accentColor = extColors.chartTeal,
                                    onClick = onOpenVisualLearningStudio,
                                    testTag = "home_visual_learning_studio_card",
                                    modifier = Modifier.weight(1f)
                                )
                                if (onOpenAdminVisualStudio != null) {
                                    ModuleActionCard(
                                        title = "Visual Studio (Admin)",
                                        subtitle = "Upload verified diagrams & edit labels",
                                        icon = Icons.Filled.AdminPanelSettings,
                                        accentColor = extColors.chartAmber,
                                        onClick = onOpenAdminVisualStudio,
                                        testTag = "home_admin_visual_studio_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ModuleActionCard(
                                    title = "Daily Schedule",
                                    subtitle = "Assigned topics & unlock tracker",
                                    icon = Icons.Filled.CalendarMonth,
                                    accentColor = extColors.chartNavy,
                                    onClick = onOpenDailySchedule,
                                    testTag = "home_daily_schedule_card",
                                    modifier = Modifier.weight(1f)
                                )
                                ModuleActionCard(
                                    title = "Daily Theory Test",
                                    subtitle = "Topic-locked MBBS theory exam",
                                    icon = Icons.Filled.Assignment,
                                    accentColor = extColors.chartTeal,
                                    onClick = onOpenDailyTheoryTest,
                                    testTag = "home_daily_theory_test_card",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ModuleActionCard(
                                    title = "Formal Exam Centre",
                                    subtitle = "Official timetable & results",
                                    icon = Icons.Filled.School,
                                    accentColor = extColors.chartNavy,
                                    onClick = onOpenFormalExamCentre,
                                    testTag = "home_formal_exam_centre_card",
                                    modifier = Modifier.weight(1f)
                                )
                                if (onOpenAcademicAdmin != null) {
                                    ModuleActionCard(
                                        title = "Academic Admin",
                                        subtitle = "Schedules, exams & AI review",
                                        icon = Icons.Filled.AdminPanelSettings,
                                        accentColor = extColors.chartAmber,
                                        onClick = onOpenAcademicAdmin,
                                        testTag = "home_academic_admin_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    ModuleActionCard(
                                        title = "Approved Notes & Cards",
                                        subtitle = "Exam notes, mark answers & flashcards",
                                        icon = Icons.Filled.Style,
                                        accentColor = extColors.chartTeal,
                                        onClick = onOpenApprovedNotesStudio,
                                        testTag = "home_approved_notes_studio_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (onOpenAdminNotesStudio != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ModuleActionCard(
                                        title = "Approved Notes & Cards",
                                        subtitle = "Exam notes, mark answers & flashcards",
                                        icon = Icons.Filled.Style,
                                        accentColor = extColors.chartTeal,
                                        onClick = onOpenApprovedNotesStudio,
                                        testTag = "home_approved_notes_studio_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                    ModuleActionCard(
                                        title = "AI Notes Studio (Admin)",
                                        subtitle = "Upload notes, OCR & publish",
                                        icon = Icons.AutoMirrored.Filled.MenuBook,
                                        accentColor = extColors.chartAmber,
                                        onClick = onOpenAdminNotesStudio,
                                        testTag = "home_admin_notes_studio_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ModuleActionCard(
                                        title = "Post-Test Review & Mistakes",
                                        subtitle = "Answer papers, AI analysis & retries",
                                        icon = Icons.Filled.Assignment,
                                        accentColor = extColors.chartNavy,
                                        onClick = onOpenPostTestReview,
                                        testTag = "home_post_test_review_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                    ModuleActionCard(
                                        title = "Analytics & Trends",
                                        subtitle = "Subject scores & exam readiness",
                                        icon = Icons.Filled.Assessment,
                                        accentColor = extColors.chartTeal,
                                        onClick = onOpenAnalytics,
                                        testTag = "home_analytics_trends_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ModuleActionCard(
                                        title = "Post-Test Review & Mistakes",
                                        subtitle = "Answer papers, AI analysis & retries",
                                        icon = Icons.Filled.Assignment,
                                        accentColor = extColors.chartNavy,
                                        onClick = onOpenPostTestReview,
                                        testTag = "home_post_test_review_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                    ModuleActionCard(
                                        title = "Guardian Privacy",
                                        subtitle = "Your Student Code & linked parents",
                                        icon = Icons.Filled.Shield,
                                        accentColor = extColors.chartTeal,
                                        onClick = onOpenGuardianSharing,
                                        testTag = "home_guardian_privacy_card",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Upcoming Exam & Daily Configuration Banner
                    item {
                        UpcomingExamAndTargetBanner(
                            data = data,
                            onOpenSettings = onNavigateToSettings,
                            onOpenCollegeExamPrep = onOpenCollegeExamPrep
                        )
                    }

                    // Personalized Study Recommendations
                    item {
                        PersonalizedRecommendationsCard(
                            recommendations = data.analytics.recommendations,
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

                    // Study Modules Grid
                    item {
                        SectionHeaderRow(
                            title = "Study & Practice Modules",
                            subtitle = "Complete MBBS theory, NEET-PG, clinical skills, and offline library",
                            actionLabel = "Analytics",
                            onAction = onOpenAnalytics
                        )
                    }

                    item {
                        LearningModulesGrid(
                            data = data,
                            onOpenStudyHub = onOpenStudyHub,
                            onOpenNeetPg = onOpenNeetPg,
                            onOpenClinicalCases = onOpenClinicalCases,
                            onOpenSpotters = onOpenSpotters,
                            onOpenPharmacology = onOpenPharmacology,
                            onOpenAnalytics = onOpenAnalytics,
                            onOpenOfflineDownloads = onOpenOfflineDownloads,
                            onOpenCollegeExamPrep = onOpenCollegeExamPrep,
                            onOpenMyWrittenAnswers = onOpenMyWrittenAnswers,
                            onOpenMedSignAdmin = onOpenMedSignAdmin
                        )
                    }

                    // Subject Performance Preview Card
                    if (data.analytics.subjectBars.isNotEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SectionHeaderRow(
                                        title = "Subject Performance Overview",
                                        actionLabel = "Full Report",
                                        onAction = onOpenAnalytics
                                    )
                                    SubjectPerformanceBarChart(
                                        items = data.analytics.subjectBars.take(4)
                                    )
                                }
                            }
                        }
                    }

                    // Recent Activity Feed
                    item {
                        RecentActivityCard(items = data.analytics.recentActivities)
                    }

                    // Academic Year Switcher
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Academic Year",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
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

                    // Active Academic Year Subjects Header
                    item {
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
                                Text("Full Syllabus")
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

                    // High-Yield Question Bank & Full Coverage CTA
                    item {
                        EmptyStateView(
                            title = "Explore Question Bank & High-Yield Queue",
                            message = "${data.coverage.totalImportedQuestions} verbatim TM questions (${data.coverage.highYieldTotal} 5★+ high-yield) are indexed across ${data.coverage.totalChapters} chapters. Open any question to read inbuilt 3-level Smart Exam Notes & diagrams.",
                            showIllustration = false,
                            actionLabel = "Open High-Yield Questions",
                            onAction = { onOpenQuestionBank(null, true) }
                        )
                    }
                    item {
                        OutlinedButton(
                            onClick = onNavigateToCoverage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_open_coverage_button")
                        ) {
                            Text("View Full Coverage Dashboard & Custom Import")
                        }
                    }
                    item {
                        com.example.ui.components.MedSignFooterBar()
                    }
                }
            }
        }
    }
}
