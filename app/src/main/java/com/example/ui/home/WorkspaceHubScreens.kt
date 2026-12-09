package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.UiState
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsPageHeader
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.ModuleActionCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SubjectPerformanceBarChart
import com.example.ui.theme.LocalMedAsColors

@Composable
fun LearnWorkspaceScreen(
    onOpenVisualLearningStudio: () -> Unit,
    onOpenQuestionChecklist: () -> Unit = {},
    onOpenSyllabus: () -> Unit,
    onOpenApprovedNotes: () -> Unit,
    onOpenQuestionBank: () -> Unit,
    onOpenOfflineDownloads: () -> Unit,
    onOpenNeetPg: () -> Unit,
    onOpenClinicalCases: () -> Unit,
    onOpenSpotters: () -> Unit,
    onOpenPharmacology: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .testTag("learn_workspace_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                MedAsPageHeader(
                    title = "Learn",
                    subtitle = "Visual diagrams, structured syllabus, exam notes & clinical skills"
                )
            }

            // Primary Featured Card: Visual Learning Studio
            item {
                FeaturedWorkspaceHeroCard(
                    badge = "3RD MBBS VISUAL SUITE",
                    title = "Visual Learning Studio",
                    subtitle = "Zoomable diagrams, flowcharts, classification tables, mnemonics & active recall for ENT, Ophthalmology, PSM & FMT.",
                    icon = Icons.Filled.Visibility,
                    accentColor = ext.chartTeal,
                    onClick = onOpenVisualLearningStudio,
                    testTag = "learn_visual_studio_hero"
                )
            }

            // TIMES MEDICO Question Preparation Checklist
            item {
                FeaturedWorkspaceHeroCard(
                    badge = "TIMES MEDICO • 360 QUESTIONS",
                    title = "Question Preparation Checklist",
                    subtitle = "Tick & revise every LAQ, SAQ and VSAQ across ENT, PSM, Ophthalmology & FMT with permanent Firebase cloud sync.",
                    icon = Icons.Filled.Checklist,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = onOpenQuestionChecklist,
                    testTag = "learn_question_checklist_hero"
                )
            }

            // Core Study Libraries (2x2)
            item {
                SectionHeaderRow(
                    title = "Study Libraries",
                    subtitle = "Official curriculum, approved notes & question banks"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModuleActionCard(
                            title = "MBBS Syllabus",
                            subtitle = "Chapters, topics & progress tracker",
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onOpenSyllabus,
                            testTag = "learn_syllabus_card",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleActionCard(
                            title = "Approved Notes",
                            subtitle = "Faculty-verified exam notes & cards",
                            icon = Icons.Filled.Style,
                            accentColor = ext.chartTeal,
                            onClick = onOpenApprovedNotes,
                            testTag = "learn_approved_notes_card",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModuleActionCard(
                            title = "TM Question Bank",
                            subtitle = "High-yield 2M, 5M & 10M university Qs",
                            icon = Icons.Filled.Quiz,
                            accentColor = ext.chartAmber,
                            onClick = onOpenQuestionBank,
                            testTag = "learn_qbank_card",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleActionCard(
                            title = "Offline Packs",
                            subtitle = "Study notes & banks without internet",
                            icon = Icons.Filled.CloudDownload,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onOpenOfflineDownloads,
                            testTag = "learn_offline_card",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Clinical & PG Practice (2x2)
            item {
                SectionHeaderRow(
                    title = "Clinical & PG Practice",
                    subtitle = "Bedside reasoning, spotters, drugs & MCQs"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModuleActionCard(
                            title = "NEET-PG MCQs",
                            subtitle = "High-yield practice & explanations",
                            icon = Icons.Filled.Analytics,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onOpenNeetPg,
                            testTag = "learn_neetpg_card",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleActionCard(
                            title = "Clinical Cases",
                            subtitle = "Ward vignettes & diagnostic reasoning",
                            icon = Icons.Filled.LocalHospital,
                            accentColor = ext.chartTeal,
                            onClick = onOpenClinicalCases,
                            testTag = "learn_clinical_cases_card",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModuleActionCard(
                            title = "Medical Spotters",
                            subtitle = "OSCE instruments, slides & specimens",
                            icon = Icons.Filled.Biotech,
                            accentColor = ext.chartAmber,
                            onClick = onOpenSpotters,
                            testTag = "learn_spotters_card",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleActionCard(
                            title = "Pharmacology",
                            subtitle = "Drug mechanisms, DOC & side effects",
                            icon = Icons.Filled.Medication,
                            accentColor = ext.chartTeal,
                            onClick = onOpenPharmacology,
                            testTag = "learn_pharmacology_card",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExamsWorkspaceScreen(
    onOpenDailyTheoryTest: () -> Unit,
    onOpenPostTestReview: () -> Unit,
    onOpenFormalExamCentre: () -> Unit,
    onOpenDailySchedule: () -> Unit,
    onOpenCollegeExamPrep: () -> Unit,
    onOpenMyWrittenAnswers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .testTag("exams_workspace_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                MedAsPageHeader(
                    title = "Exams",
                    subtitle = "Theory assessments, AI paper evaluation & full-marks review"
                )
            }

            // Primary Featured Card: Daily Theory Test
            item {
                FeaturedWorkspaceHeroCard(
                    badge = "TOPIC-LOCKED ASSESSMENT",
                    title = "Daily Theory Test",
                    subtitle = "Complete today's assigned topics, write structured university answers, and receive line-by-line AI evaluation with full-marks model answers.",
                    icon = Icons.Filled.Assignment,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = onOpenDailyTheoryTest,
                    testTag = "exams_daily_test_hero"
                )
            }

            item {
                SectionHeaderRow(
                    title = "Evaluation & Exam Suite",
                    subtitle = "Review mistakes, formal university timetables & written archives"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModuleActionCard(
                            title = "Post-Test Review",
                            subtitle = "Mistakes, marks & full-marks answers",
                            icon = Icons.Filled.FactCheck,
                            accentColor = ext.chartTeal,
                            onClick = onOpenPostTestReview,
                            testTag = "exams_post_test_card",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleActionCard(
                            title = "Formal Exam Centre",
                            subtitle = "Official exams, schedules & results",
                            icon = Icons.Filled.School,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onOpenFormalExamCentre,
                            testTag = "exams_formal_centre_card",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModuleActionCard(
                            title = "College Exam Prep",
                            subtitle = "University blueprints & custom papers",
                            icon = Icons.Filled.CalendarMonth,
                            accentColor = ext.chartAmber,
                            onClick = onOpenCollegeExamPrep,
                            testTag = "exams_college_prep_card",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleActionCard(
                            title = "My Written Answers",
                            subtitle = "Uploaded answer sheets & feedback",
                            icon = Icons.Filled.EditNote,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onOpenMyWrittenAnswers,
                            testTag = "exams_written_answers_card",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                WorkspaceSettingsRowCard(
                    rows = listOf(
                        WorkspaceRowItem(
                            title = "Daily Study Schedule",
                            subtitle = "Check assigned topics & unlock today's theory test",
                            icon = Icons.Filled.CalendarMonth,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = onOpenDailySchedule
                        )
                    )
                )
            }
        }
    }
}

@Composable
fun ProgressWorkspaceScreen(
    viewModel: HomeViewModel,
    onOpenAnalytics: () -> Unit,
    onOpenStudyHub: (String) -> Unit,
    onOpenGuardianSharing: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAcademicAdmin: (() -> Unit)? = null,
    onOpenAdminVisualStudio: (() -> Unit)? = null,
    onOpenAdminNotesStudio: (() -> Unit)? = null,
    onOpenMedSignAdmin: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = LocalMedAsColors.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (val uiState = state) {
            is UiState.Loading -> LoadingStateView(modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .padding(20.dp)
                ) {
                    MedAsPageHeader(title = "Progress", subtitle = "Analytics, recall & settings")
                    Spacer(Modifier.height(16.dp))
                    WorkspaceSettingsRowCard(
                        rows = listOf(
                            WorkspaceRowItem(
                                title = "Settings & Theme",
                                subtitle = "Preferences, cloud sync & account",
                                icon = Icons.Filled.Settings,
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = onOpenSettings
                            )
                        )
                    )
                }
            }
            is UiState.Success -> {
                val data = uiState.data
                val todayHours = data.analytics.todayStudiedMinutes / 60
                val todayMins = data.analytics.todayStudiedMinutes % 60

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 860.dp)
                        .fillMaxSize()
                        .testTag("progress_workspace_list"),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    item {
                        MedAsPageHeader(
                            title = "Progress",
                            subtitle = "Analytics, active recall & workspace settings",
                            trailingContent = {
                                IconButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("progress_settings_icon_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = "Settings",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        )
                    }

                    // Key Study Metrics Row
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatMetricCard(
                                label = "Daily Study Target",
                                value = "${todayHours}h ${todayMins}m / ${data.preferences.dailyTargetHours}h",
                                subtitle = "${data.stage4Summary.todayPendingTasks} planner tasks due",
                                icon = Icons.Filled.Schedule,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { onOpenStudyHub("PLANNER") },
                                testTag = "progress_daily_target_card",
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                label = "Pending Revisions",
                                value = "${data.stage4Summary.dueFlashcards} Cards",
                                subtitle = "${data.stage4Summary.revisionBookCount} saved in Revision Book",
                                icon = Icons.Filled.Style,
                                accentColor = ext.chartTeal,
                                onClick = { onOpenStudyHub("FLASHCARDS") },
                                testTag = "progress_pending_revisions_card",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Subject Performance Chart
                    if (data.analytics.subjectBars.isNotEmpty()) {
                        item {
                            MedAsSurfaceCard {
                                SectionHeaderRow(
                                    title = "Subject Performance",
                                    actionLabel = "Full Report",
                                    onAction = onOpenAnalytics
                                )
                                SubjectPerformanceBarChart(
                                    items = data.analytics.subjectBars.take(4)
                                )
                            }
                        }
                    }

                    // Active Recall & Study Hub Tools
                    item {
                        SectionHeaderRow(
                            title = "Revision & Recall Tools",
                            subtitle = "Planner, flashcards & personal revision book"
                        )
                    }

                    item {
                        WorkspaceSettingsRowCard(
                            rows = listOf(
                                WorkspaceRowItem(
                                    title = "Performance Analytics",
                                    subtitle = "Readiness trends, accuracy & weak chapters",
                                    icon = Icons.Filled.Analytics,
                                    accent = MaterialTheme.colorScheme.primary,
                                    onClick = onOpenAnalytics
                                ),
                                WorkspaceRowItem(
                                    title = "Study Planner & Flashcards",
                                    subtitle = "Daily goals, spaced repetition & active recall",
                                    icon = Icons.Filled.Style,
                                    accent = ext.chartTeal,
                                    onClick = { onOpenStudyHub("FLASHCARDS") }
                                ),
                                WorkspaceRowItem(
                                    title = "Saved Revision Book",
                                    subtitle = "${data.stage4Summary.revisionBookCount} bookmarked high-yield answers",
                                    icon = Icons.Filled.Bookmark,
                                    accent = ext.chartAmber,
                                    onClick = { onOpenStudyHub("REVISION") }
                                )
                            )
                        )
                    }

                    // Account, Privacy & Settings
                    item {
                        SectionHeaderRow(
                            title = "Account & Preferences",
                            subtitle = "Theme, cloud sync & guardian transparency"
                        )
                    }

                    item {
                        WorkspaceSettingsRowCard(
                            rows = listOf(
                                WorkspaceRowItem(
                                    title = "Guardian Privacy",
                                    subtitle = "Your Student Code & linked parent permissions",
                                    icon = Icons.Filled.Shield,
                                    accent = ext.chartTeal,
                                    onClick = onOpenGuardianSharing
                                ),
                                WorkspaceRowItem(
                                    title = "App Settings & Theme",
                                    subtitle = "Pearl Light / Midnight Dark mode, MBBS year & sync",
                                    icon = Icons.Filled.Settings,
                                    accent = MaterialTheme.colorScheme.primary,
                                    onClick = onOpenSettings
                                )
                            )
                        )
                    }

                    // Admin Tools (only visible to verified Admin accounts)
                    if (onOpenAcademicAdmin != null) {
                        item {
                            SectionHeaderRow(
                                title = "Administrator Consoles",
                                subtitle = "Verified faculty oversight & diagram governance"
                            )
                        }
                        item {
                            val adminRows = buildList {
                                add(
                                    WorkspaceRowItem(
                                        title = "Academic Admin Console",
                                        subtitle = "Schedules, formal exams & AI paper approvals",
                                        icon = Icons.Filled.AdminPanelSettings,
                                        accent = ext.chartAmber,
                                        onClick = onOpenAcademicAdmin
                                    )
                                )
                                if (onOpenAdminVisualStudio != null) {
                                    add(
                                        WorkspaceRowItem(
                                            title = "Visual Studio (Admin)",
                                            subtitle = "Upload verified diagrams, edit labels & publish",
                                            icon = Icons.Filled.Visibility,
                                            accent = ext.chartTeal,
                                            onClick = onOpenAdminVisualStudio
                                        )
                                    )
                                }
                                if (onOpenAdminNotesStudio != null) {
                                    add(
                                        WorkspaceRowItem(
                                            title = "AI Notes Studio (Admin)",
                                            subtitle = "Upload notes, OCR & publish exam answers",
                                            icon = Icons.AutoMirrored.Filled.MenuBook,
                                            accent = MaterialTheme.colorScheme.primary,
                                            onClick = onOpenAdminNotesStudio
                                        )
                                    )
                                }
                                if (onOpenMedSignAdmin != null) {
                                    add(
                                        WorkspaceRowItem(
                                            title = "MED SIGN College Admin",
                                            subtitle = "Institution syllabus & question bank management",
                                            icon = Icons.Filled.School,
                                            accent = ext.chartAmber,
                                            onClick = onOpenMedSignAdmin
                                        )
                                    )
                                }
                            }
                            WorkspaceSettingsRowCard(rows = adminRows)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedWorkspaceHeroCard(
    badge: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = accentColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class WorkspaceRowItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
private fun WorkspaceSettingsRowCard(rows: List<WorkspaceRowItem>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 66.dp),
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = item.onClick)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(item.accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = item.accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
