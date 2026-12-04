package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.analytics.RecentActivityItem
import com.example.data.analytics.RecommendationTarget
import com.example.data.analytics.StudyRecommendation
import com.example.ui.components.AcademicReadinessRing
import com.example.ui.components.ModuleActionCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmPriorityBadge
import com.example.ui.theme.LocalMedAsColors
import java.text.DateFormat
import java.util.Date

@Composable
internal fun HeroReadinessCard(
    data: HomeDashboardData,
    onOpenAnalytics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpenAnalytics),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ext.heroCardContainer)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_medas_hero),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(ext.heroGradientStart, ext.heroGradientEnd)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TmPriorityBadge(
                            label = if (data.coverage.totalImportedQuestions > 0) {
                                "${data.coverage.importedBatchesCount} TM Banks Active"
                            } else {
                                "Syncing Question Bank"
                            }
                        )
                        Text(
                            text = "Academic Readiness",
                            style = MaterialTheme.typography.titleLarge,
                            color = ext.heroOnPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${data.coverage.completedAnswers}/${data.coverage.totalImportedQuestions} TM answers • ${data.analytics.neetPgAccuracyPercent}% PG accuracy",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.heroMutedInk
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    AcademicReadinessRing(
                        percent = data.analytics.overallReadinessPercent,
                        centerLabel = "Ready",
                        progressColor = ext.heroAccent,
                        textColor = ext.heroOnPrimary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroMetricPill(
                        label = "Imported Qs",
                        value = "${data.coverage.totalImportedQuestions}",
                        accentColor = ext.heroAccent,
                        mutedTextColor = ext.heroMutedInk,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricPill(
                        label = "5★+ High-Yield",
                        value = "${data.coverage.highYieldTotal}",
                        accentColor = ext.heroAccent,
                        mutedTextColor = ext.heroMutedInk,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricPill(
                        label = "Revision %",
                        value = "${data.analytics.revisionCompletionPercent}%",
                        accentColor = ext.heroAccent,
                        mutedTextColor = ext.heroMutedInk,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(
    label: String,
    value: String,
    accentColor: Color,
    mutedTextColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = Color.White.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = mutedTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun UpcomingExamAndTargetBanner(
    data: HomeDashboardData,
    onOpenSettings: () -> Unit,
    onOpenCollegeExamPrep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val examLabel = data.preferences.examCountdownLabel.ifBlank {
        "Set your upcoming Prof / Internal exam target"
    }
    val studiedHours = data.analytics.todayStudiedMinutes / 60
    val studiedRemMins = data.analytics.todayStudiedMinutes % 60
    val studiedText = if (data.analytics.todayStudiedMinutes == 0) {
        "0h logged today"
    } else {
        "${studiedHours}h ${studiedRemMins}m / ${data.preferences.dailyTargetHours}h"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Event,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Upcoming Examination",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = examLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_edit_prefs_button")
                ) {
                    Text("Adjust")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today: $studiedText • Default ${data.preferences.defaultMarks.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenCollegeExamPrep) {
                    Text("College Exams")
                }
            }
        }
    }
}

@Composable
internal fun PersonalizedRecommendationsCard(
    recommendations: List<StudyRecommendation>,
    onRecommendationClick: (StudyRecommendation) -> Unit,
    modifier: Modifier = Modifier
) {
    if (recommendations.isEmpty()) return
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Personalized Study Recommendations",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            recommendations.forEachIndexed { idx, rec ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onRecommendationClick(rec) }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .testTag("home_recommendation_${rec.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusBadge(
                                text = rec.priorityLabel,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = rec.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Text(
                            text = rec.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open recommendation",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun LearningModulesGrid(
    data: HomeDashboardData,
    onOpenStudyHub: (String) -> Unit,
    onOpenNeetPg: () -> Unit,
    onOpenClinicalCases: () -> Unit,
    onOpenSpotters: () -> Unit,
    onOpenPharmacology: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenOfflineDownloads: () -> Unit,
    onOpenCollegeExamPrep: () -> Unit,
    onOpenMyWrittenAnswers: () -> Unit,
    onOpenMedSignAdmin: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Row 1: PG & Clinical Mastery
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModuleActionCard(
                title = "NEET-PG Hub",
                subtitle = "Clinical MCQs, PYQs & +4/-1 Timed Mocks",
                badgeText = if (data.analytics.neetPgAttemptedCount > 0) "${data.analytics.neetPgAccuracyPercent}%" else "New",
                icon = Icons.Filled.Quiz,
                accentColor = ext.chartTeal,
                onClick = onOpenNeetPg,
                testTag = "home_open_neetpg_button",
                modifier = Modifier.weight(1f)
            )
            ModuleActionCard(
                title = "Clinical Cases",
                subtitle = "Stepwise diagnosis & ward management sims",
                badgeText = "${data.analytics.clinicalCasesCompleted} Done",
                icon = Icons.Filled.LocalHospital,
                accentColor = ext.chartNavy,
                onClick = onOpenClinicalCases,
                testTag = "home_open_clinical_cases_button",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 2: Image ID & Pharmacology
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModuleActionCard(
                title = "Image Spotters",
                subtitle = "ECG, CXR, CT Brain, smears & fundus ID",
                badgeText = if (data.analytics.spotterAccuracyPercent > 0) "${data.analytics.spotterAccuracyPercent}%" else "Atlas",
                icon = Icons.Filled.Biotech,
                accentColor = ext.chartIndigo,
                onClick = onOpenSpotters,
                testTag = "home_open_spotters_button",
                modifier = Modifier.weight(1f)
            )
            ModuleActionCard(
                title = "Pharmacology",
                subtitle = "Drug MOA, uses, ADRs & antidote recall",
                badgeText = "${data.analytics.pharmaMasteredCount} Mastered",
                icon = Icons.Filled.Medication,
                accentColor = ext.chartAmber,
                onClick = onOpenPharmacology,
                testTag = "home_open_pharma_button",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 3: Study Planner & Flashcards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModuleActionCard(
                title = "Study Planner",
                subtitle = "Daily targets, priorities & revision schedule",
                badgeText = "${data.stage4Summary.todayPendingTasks} due",
                icon = Icons.Filled.CalendarMonth,
                accentColor = ext.chartTeal,
                onClick = { onOpenStudyHub("PLANNER") },
                testTag = "home_open_planner_button",
                modifier = Modifier.weight(1f)
            )
            ModuleActionCard(
                title = "Flashcards",
                subtitle = "SM-2 spaced repetition active recall",
                badgeText = "${data.stage4Summary.dueFlashcards} due",
                icon = Icons.Filled.Style,
                accentColor = ext.chartNavy,
                onClick = { onOpenStudyHub("FLASHCARDS") },
                testTag = "home_open_flashcards_button",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 4: Revision Book & Practical Viva
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModuleActionCard(
                title = "Revision Book",
                subtitle = "Saved exam answers, notes & PDF export",
                badgeText = "${data.stage4Summary.revisionBookCount} saved",
                icon = Icons.Filled.Bookmark,
                accentColor = ext.chartAmber,
                onClick = { onOpenStudyHub("REVISION_BOOK") },
                testTag = "home_open_revision_book_button",
                modifier = Modifier.weight(1f)
            )
            ModuleActionCard(
                title = "Viva & OSCE",
                subtitle = "Table viva stations & instrument traps",
                badgeText = "${data.stage4Summary.masteredVivaStations}/${data.stage4Summary.totalVivaStations}",
                icon = Icons.Filled.MedicalServices,
                accentColor = ext.chartIndigo,
                onClick = { onOpenStudyHub("VIVA") },
                testTag = "home_open_viva_button",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 5: Mock Exam & Analytics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModuleActionCard(
                title = "Theory Mocks",
                subtitle = "Timed LAQ/SAQ papers & self-rubric",
                badgeText = "${data.stage4Summary.completedMockExams} done",
                icon = Icons.Filled.Timer,
                accentColor = ext.chartNavy,
                onClick = { onOpenStudyHub("MOCK_EXAM") },
                testTag = "home_open_mock_exam_button",
                modifier = Modifier.weight(1f)
            )
            ModuleActionCard(
                title = "Analytics",
                subtitle = "Subject scores, hours, weak areas & trends",
                badgeText = "${data.analytics.overallReadinessPercent}%",
                icon = Icons.Filled.Analytics,
                accentColor = ext.chartTeal,
                onClick = onOpenAnalytics,
                testTag = "home_open_analytics_button",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 6: College Prep & Written Answers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModuleActionCard(
                title = "College Exam Prep",
                subtitle = "Official college syllabus & TM mapping",
                icon = Icons.Filled.School,
                accentColor = ext.chartNavy,
                onClick = onOpenCollegeExamPrep,
                testTag = "home_open_college_prep_button",
                modifier = Modifier.weight(1f)
            )
            ModuleActionCard(
                title = "My Written Answers",
                subtitle = "Upload handwritten sheets & AI grading",
                icon = Icons.Filled.EditNote,
                accentColor = ext.chartTeal,
                onClick = onOpenMyWrittenAnswers,
                testTag = "home_open_written_answers_button",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 7: Offline Library & Med-Sign Admin (if authorized)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModuleActionCard(
                title = "Offline Library",
                subtitle = "Download notes, flashcards & sync status",
                badgeText = if (data.isOnline) "Online" else "Offline",
                icon = Icons.Filled.CloudDownload,
                accentColor = ext.chartTeal,
                onClick = onOpenOfflineDownloads,
                testTag = "home_open_offline_button",
                modifier = Modifier.weight(1f)
            )
            if (onOpenMedSignAdmin != null) {
                ModuleActionCard(
                    title = "Med-Sign Admin",
                    subtitle = "Colleges, syllabi, tests & grading",
                    badgeText = "Faculty",
                    icon = Icons.Filled.AdminPanelSettings,
                    accentColor = ext.chartCrimson,
                    onClick = onOpenMedSignAdmin,
                    testTag = "home_open_medsign_admin_button",
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun RecentActivityCard(
    items: List<RecentActivityItem>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val formatter = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Recent Study Activity",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            items.take(5).forEachIndexed { idx, act ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = act.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${act.category} • ${act.detail}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatter.format(Date(act.timestampMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
