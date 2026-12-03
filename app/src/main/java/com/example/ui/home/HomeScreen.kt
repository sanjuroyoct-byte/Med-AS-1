package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SubjectCard
import com.example.ui.components.TmPriorityBadge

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
    onOpenMedSignAdmin: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
                        .widthIn(max = 840.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header Row
                    item {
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
                                    text = "Hello, $greetingName",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = buildString {
                                        append(data.activeYear?.title ?: "MBBS")
                                        if (data.preferences.universityName.isNotBlank()) {
                                            append(" • ${data.preferences.universityName}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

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

                    // Hero Coverage & TM Readiness Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0B2545))
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_medas_hero),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp),
                                    contentScale = ContentScale.Crop
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color(0xF00B2545),
                                                    Color(0xB30B2545)
                                                )
                                            )
                                        )
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Question Bank & Notes Status",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                        TmPriorityBadge(
                                            label = if (data.coverage.totalImportedQuestions > 0) {
                                                "${data.coverage.importedBatchesCount} TM Banks"
                                            } else {
                                                "Importing TM..."
                                            }
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CoverageMetricPill(
                                            label = "Imported Qs",
                                            value = "${data.coverage.totalImportedQuestions}",
                                            modifier = Modifier.weight(1f)
                                        )
                                        CoverageMetricPill(
                                            label = "5★+ High-Yield",
                                            value = "${data.coverage.highYieldTotal}",
                                            modifier = Modifier.weight(1f)
                                        )
                                        CoverageMetricPill(
                                            label = "Completed",
                                            value = "${data.coverage.completedAnswers}",
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Text(
                                        text = if (data.coverage.totalImportedQuestions > 0) {
                                            "${data.coverage.pendingAnswers} TM questions pending Smart Exam Notes • ${data.coverage.duplicateLinksCount} overlap links mapped."
                                        } else {
                                            "Third MBBS TM tracks (ENT, Ophthalmology, FMT & Community Medicine/PSM) are syncing into your local library."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFD9E6FA)
                                    )
                                }
                            }
                        }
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
                                                if (year.isTmPrioritized) {
                                                    "${year.shortLabel} ★"
                                                } else {
                                                    year.shortLabel
                                                }
                                            )
                                        },
                                        modifier = Modifier.testTag("home_year_chip_${year.id}")
                                    )
                                }
                            }
                        }
                    }

                    // Today's Study Target & Exam Format Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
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
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Today's Study Configuration",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    TextButton(
                                        onClick = onNavigateToSettings,
                                        modifier = Modifier.testTag("home_edit_prefs_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Adjust")
                                    }
                                }

                                Text(
                                    text = "Daily target: ${data.preferences.dailyTargetHours} hours • Default notes: ${data.preferences.defaultMarks.label} (${data.preferences.defaultMarks.formatLabel}) • ${data.preferences.preferredLevel.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Stage 4 Study Hub Quick Access (Planner • Flashcards • Revision Book)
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
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoStories,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Study Hub: Planner, Flashcards, Viva & Mock Exam",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onOpenStudyHub("PLANNER") },
                                        modifier = Modifier.testTag("home_open_planner_button")
                                    ) {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Planner (${data.stage4Summary.todayPendingTasks} due)")
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenStudyHub("FLASHCARDS") },
                                        modifier = Modifier.testTag("home_open_flashcards_button")
                                    ) {
                                        Icon(Icons.Filled.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Flashcards (${data.stage4Summary.dueFlashcards} due)")
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenStudyHub("REVISION_BOOK") },
                                        modifier = Modifier.testTag("home_open_revision_book_button")
                                    ) {
                                        Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Revision Book (${data.stage4Summary.revisionBookCount})")
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenStudyHub("VIVA") },
                                        modifier = Modifier.testTag("home_open_viva_button")
                                    ) {
                                        Icon(Icons.Filled.MedicalServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Viva & OSCE (${data.stage4Summary.masteredVivaStations}/${data.stage4Summary.totalVivaStations})")
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenStudyHub("MOCK_EXAM") },
                                        modifier = Modifier.testTag("home_open_mock_exam_button")
                                    ) {
                                        Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Mock Exam (${data.stage4Summary.completedMockExams})")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenCollegeExamPrep,
                                        modifier = Modifier.testTag("home_open_college_prep_button")
                                    ) {
                                        Icon(Icons.Filled.School, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("College Exam Prep")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenMyWrittenAnswers,
                                        modifier = Modifier.testTag("home_open_written_answers_button")
                                    ) {
                                        Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("My Written Answers")
                                    }
                                    if (onOpenMedSignAdmin != null) {
                                        OutlinedButton(
                                            onClick = onOpenMedSignAdmin,
                                            modifier = Modifier.testTag("home_open_medsign_admin_button")
                                        ) {
                                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Med-Sign Admin")
                                        }
                                    }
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

                    // Direct Coverage & High-Yield Question Bank CTA
                    item {
                        EmptyStateView(
                            title = "Explore Question Bank & High-Yield Queue",
                            message = "${data.coverage.totalImportedQuestions} verbatim TM questions (${data.coverage.highYieldTotal} 5★+ high-yield) are indexed across ${data.coverage.totalChapters} chapters. Open any question to generate 3-level Smart Exam Notes & diagrams.",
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
                }
            }
        }
    }
}

@Composable
private fun CoverageMetricPill(
    label: String,
    value: String,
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
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFF56D4CE),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE2E8F0)
            )
        }
    }
}
