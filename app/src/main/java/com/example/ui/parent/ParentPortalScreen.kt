package com.example.ui.parent

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.DailyAcademicReviewSummary
import com.example.domain.model.DailyReviewGateStatus
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.ParentAdminMessage
import com.example.domain.model.ParentAssessmentRecord
import com.example.domain.model.ParentLinkRequest
import com.example.domain.model.ParentLinkRequestStatus
import com.example.domain.model.ParentMarkStatus
import com.example.domain.model.ParentMonitoringSnapshot
import com.example.domain.model.ParentNotificationCategory
import com.example.domain.model.ParentNotificationPreferences
import com.example.domain.model.ParentRelationship
import com.example.domain.model.ScheduleTopicStatus
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.formatMarks

@Composable
fun ParentPortalScreen(
    viewModel: ParentPortalViewModel,
    onNavigateBack: (() -> Unit)? = null,
    onSignOut: () -> Unit,
    onOpenPostTestReview: (studentUid: String, submissionId: String?) -> Unit = { _, _ -> }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showLinkDialog by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.exportWeeklyReportPdfToUri(context, uri)
        }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    LaunchedEffect(selectedTab, state.selectedStudentUid) {
        if (selectedTab == 5) {
            viewModel.markAdminRepliesRead()
        }
    }

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = "Parent / Guardian Portal",
                subtitle = "MED SIGN · Read-Only Academic Monitoring",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = { showLinkDialog = true }) {
                        Icon(Icons.Filled.AddLink, contentDescription = "Link Student with Invitation Code")
                    }
                    IconButton(onClick = { viewModel.syncNow() }) {
                        Icon(Icons.Filled.Sync, contentDescription = "Sync Academic Data")
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Secure Sign Out")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Security & Read-Only Banner
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Strictly Read-Only Guardian Access • Linked students only • No editing of schedules, answers, or marks",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            if (state.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.activeLinks.isEmpty()) {
                ParentLinkingOnboardingView(
                    parentName = state.parentName,
                    parentContact = state.parentContact,
                    isContactVerified = state.isContactVerified,
                    requests = state.linkRequests,
                    isSubmitting = state.isSubmitting,
                    onSaveProfileName = { viewModel.updateParentProfileName(it) },
                    onResendVerification = { viewModel.resendVerificationEmail() },
                    onRefreshVerification = { viewModel.refreshEmailVerificationStatus() },
                    onRedeemCode = { code, rel, name -> viewModel.redeemInvitationCode(code, rel, name) }
                )
            } else {
                // Multi-student switcher if guardian is linked to >1 student
                if (state.activeLinks.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.activeLinks.forEach { link ->
                            FilterChip(
                                selected = link.studentUid == state.selectedStudentUid,
                                onClick = { viewModel.selectStudent(link.studentUid) },
                                label = { Text("${link.studentName} (${link.relationship.displayLabel})") }
                            )
                        }
                    }
                }

                val pendingReviewsCount = state.dailyReviewSummaries.count {
                    it.gateStatus == DailyReviewGateStatus.PENDING_PARENT_REVIEW ||
                        it.gateStatus == DailyReviewGateStatus.GRACE_PERIOD_EXPIRED
                }
                val unreadReplies = state.snapshot?.unreadAdminRepliesCount ?: 0
                val notifCount = state.snapshot?.notifications?.size ?: 0
                val tabs = listOf(
                    "Dashboard",
                    if (pendingReviewsCount > 0) "Daily Reviews ($pendingReviewsCount)" else "Daily Reviews",
                    "Analytics",
                    "Weekly Report",
                    "Alerts ($notifCount)",
                    if (unreadReplies > 0) "Admin Chat ($unreadReplies)" else "Admin Chat"
                )

                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label, maxLines = 1) }
                        )
                    }
                }

                val snapshot = state.snapshot
                if (snapshot == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    when (selectedTab) {
                        0 -> ParentDashboardTab(
                            snapshot = snapshot,
                            pendingReviewsCount = pendingReviewsCount,
                            onOpenDailyReviews = { selectedTab = 1 },
                            onOpenPostTestReview = { submissionId ->
                                onOpenPostTestReview(snapshot.studentProfile.studentUid, submissionId)
                            }
                        )
                        1 -> ParentDailyReviewsTab(
                            summaries = state.dailyReviewSummaries,
                            isSubmitting = state.isSubmitting,
                            onSubmitReview = { epochDay, rating, feedback ->
                                viewModel.submitDailySatisfactionReview(epochDay, rating, feedback)
                            }
                        )
                        2 -> ParentAnalyticsTab(snapshot = snapshot)
                        3 -> ParentWeeklyReportTab(
                            snapshot = snapshot,
                            onSavePdf = {
                                val safeCode = snapshot.weeklyReport.studentCode.ifBlank { "Student" }
                                savePdfLauncher.launch("MED_SIGN_Weekly_Report_${safeCode}.pdf")
                            },
                            onSharePdf = {
                                viewModel.exportWeeklyReportPdfToCache(context) { file ->
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(
                                            Intent.EXTRA_SUBJECT,
                                            "MED SIGN Weekly Academic Report — ${snapshot.studentProfile.fullName}"
                                        )
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Weekly Academic Report"))
                                }
                            }
                        )
                        4 -> ParentAlertsAndPrefsTab(
                            snapshot = snapshot,
                            prefs = state.notificationPrefs,
                            onUpdatePrefs = { viewModel.updateNotificationPrefs(it) }
                        )
                        5 -> ParentAdminChatTab(
                            snapshot = snapshot,
                            messages = state.messages,
                            isSubmitting = state.isSubmitting,
                            onSendMessage = { subject, body -> viewModel.sendMessageToAdmin(subject, body) }
                        )
                    }
                }
            }
        }
    }

    if (showLinkDialog) {
        RedeemInvitationDialog(
            isSubmitting = state.isSubmitting,
            onDismiss = { showLinkDialog = false },
            onSubmit = { code, rel ->
                viewModel.redeemInvitationCode(code, rel)
                showLinkDialog = false
            }
        )
    }
}

@Composable
private fun ParentLinkingOnboardingView(
    parentName: String,
    parentContact: String,
    isContactVerified: Boolean,
    requests: List<ParentLinkRequest>,
    isSubmitting: Boolean,
    onSaveProfileName: (String) -> Unit,
    onResendVerification: () -> Unit,
    onRefreshVerification: () -> Unit,
    onRedeemCode: (String, ParentRelationship, String) -> Unit
) {
    var fullNameInput by remember(parentName) { mutableStateOf(parentName) }
    var codeInput by remember { mutableStateOf("") }
    var selectedRelationship by remember { mutableStateOf(ParentRelationship.MOTHER) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MedAsSurfaceCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = "Complete Profile & Link Student",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Account: ${parentContact.ifBlank { "No verified contact" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Confirm your Parent / Guardian profile and enter the single-use 24-hour invitation code issued by the Administrator. Only after Admin approval will linked student records become accessible.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!isContactVerified) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Email Verification Required",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Open the verification link sent to your email address, then tap Refresh Status to unlock code redemption.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onResendVerification,
                                    enabled = !isSubmitting
                                ) {
                                    Text("Resend Email")
                                }
                                Button(
                                    onClick = onRefreshVerification,
                                    enabled = !isSubmitting
                                ) {
                                    Text("I've Verified — Refresh")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = fullNameInput,
                        onValueChange = { fullNameInput = it },
                        label = { Text("Parent / Guardian Full Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { onSaveProfileName(fullNameInput) },
                        enabled = fullNameInput.trim().length >= 2 && !isSubmitting
                    ) {
                        Text("Save")
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.uppercase() },
                    label = { Text("Admin Invitation Code (MEDP-XXXX-XXXX-XXXX)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Relationship to Student",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParentRelationship.entries.forEach { rel ->
                        FilterChip(
                            selected = selectedRelationship == rel,
                            onClick = { selectedRelationship = rel },
                            label = { Text(rel.displayLabel) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onRedeemCode(codeInput, selectedRelationship, fullNameInput) },
                    enabled = codeInput.trim().length >= 12 && fullNameInput.trim().length >= 2 && !isSubmitting && isContactVerified,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Submit Linking Request")
                }
            }
        }

        if (requests.isNotEmpty()) {
            item {
                Text(
                    text = "Your Link Verification Requests",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(requests, key = { it.requestId }) { req ->
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${req.studentName} (${req.studentCode})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Code ${req.invitationCodeHint} • ${req.relationship.displayLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusTag(
                            label = req.status.displayLabel,
                            containerColor = when (req.status) {
                                ParentLinkRequestStatus.APPROVED -> MaterialTheme.colorScheme.primaryContainer
                                ParentLinkRequestStatus.PENDING -> MaterialTheme.colorScheme.tertiaryContainer
                                ParentLinkRequestStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
                            },
                            contentColor = when (req.status) {
                                ParentLinkRequestStatus.APPROVED -> MaterialTheme.colorScheme.onPrimaryContainer
                                ParentLinkRequestStatus.PENDING -> MaterialTheme.colorScheme.onTertiaryContainer
                                ParentLinkRequestStatus.REJECTED -> MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }
                    if (req.reviewNotes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Admin Note: ${req.reviewNotes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentDashboardTab(
    snapshot: ParentMonitoringSnapshot,
    pendingReviewsCount: Int,
    onOpenDailyReviews: () -> Unit,
    onOpenPostTestReview: (submissionId: String?) -> Unit = {}
) {
    val todayCompleted = snapshot.todayTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
    val todayTotal = snapshot.todayTopics.size
    val todayPct = if (todayTotal > 0) (todayCompleted * 100) / todayTotal else 0
    val publishedCount = (snapshot.dailyTestRecords + snapshot.formalExamRecords)
        .count { it.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Published Results & Answer Papers (Read-Only)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (publishedCount > 0) {
                                "$publishedCount admin-published evaluation(s) available with original answer sheets, question-wise marks, mistake analysis & trends."
                            } else {
                                "Inspect admin-published test results, original handwritten answer sheets, and topic-wise weakness trends once published."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onOpenPostTestReview(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Published Answer Papers & Mistake Analysis")
                }
            }
        }
        if (pendingReviewsCount > 0) {
            item {
                MedAsSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    borderColor = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$pendingReviewsCount Daily Satisfaction Review(s) Pending",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Review ${snapshot.studentProfile.fullName}'s completed daily topics & test submission to unlock tomorrow's schedule.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onOpenDailyReviews,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Review & Rate Daily Progress")
                    }
                }
            }
        }

        // Linked Student Identity Card
        item {
            MedAsSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snapshot.studentProfile.fullName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                append("ID: ${snapshot.studentProfile.studentCode}")
                                if (snapshot.studentProfile.academicYearLabel.isNotBlank()) {
                                    append(" • ${snapshot.studentProfile.academicYearLabel}")
                                }
                                if (snapshot.studentProfile.collegeName.isNotBlank()) {
                                    append(" • ${snapshot.studentProfile.collegeName}")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusTag(
                        label = snapshot.link.relationship.displayLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMiniBox(
                        title = "Today's Topics",
                        value = "$todayCompleted/$todayTotal",
                        subtitle = "$todayPct% complete",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniBox(
                        title = "Daily Tests",
                        value = "${snapshot.dailyTestParticipationCount}",
                        subtitle = "of ${snapshot.scheduledDailyTestsCount.coerceAtLeast(snapshot.dailyTestParticipationCount)} scheduled",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniBox(
                        title = "Overdue",
                        value = "${snapshot.pendingAndOverdueTopics.count { it.effectiveStatus(AcademicDateUtils.todayEpochDay()) == ScheduleTopicStatus.OVERDUE }}",
                        subtitle = "Pending: ${snapshot.pendingAndOverdueTopics.size}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Weekly & Monthly Performance Overview
        item {
            MedAsSurfaceCard {
                Text(
                    text = "Weekly & Monthly Performance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMiniBox(
                        title = "This Week",
                        value = "${snapshot.weeklyReport.completedTopicsCount}/${snapshot.weeklyReport.assignedTopicsCount}",
                        subtitle = "Approved Avg: ${snapshot.weeklyReport.averageApprovedScorePercent?.let { "$it%" } ?: "Pending"}",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniBox(
                        title = "Last 30 Days",
                        value = "${snapshot.monthlySummary.topicCompletionPercent}%",
                        subtitle = "Published Avg: ${snapshot.monthlySummary.averagePublishedScorePercent?.let { "$it%" } ?: "—"}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Exam Readiness: ${snapshot.analytics.examReadinessLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${snapshot.analytics.examReadinessScore}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (snapshot.analytics.examReadinessScore / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }

        // Today's Assigned Academic Schedule (Strictly Read-Only)
        item {
            SectionTitleRow(
                icon = Icons.Filled.Schedule,
                title = "Today's Assigned Topics (${snapshot.todayTopics.size})"
            )
        }
        if (snapshot.todayTopics.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No academic topics are scheduled for today yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(snapshot.todayTopics, key = { it.id }) { topic ->
                val effStatus = topic.effectiveStatus(AcademicDateUtils.todayEpochDay())
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = topic.topicTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${topic.subjectName} • ${topic.chapterTitle} • ${topic.expectedMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusTag(
                            label = effStatus.label,
                            containerColor = when (effStatus) {
                                ScheduleTopicStatus.COMPLETED -> MaterialTheme.colorScheme.primaryContainer
                                ScheduleTopicStatus.OVERDUE -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when (effStatus) {
                                ScheduleTopicStatus.COMPLETED -> MaterialTheme.colorScheme.onPrimaryContainer
                                ScheduleTopicStatus.OVERDUE -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        // Pending & Overdue Topics
        if (snapshot.pendingAndOverdueTopics.isNotEmpty()) {
            item {
                SectionTitleRow(
                    icon = Icons.Filled.Warning,
                    title = "Pending & Overdue Topics (${snapshot.pendingAndOverdueTopics.size})"
                )
            }
            items(snapshot.pendingAndOverdueTopics.take(6), key = { "po_${it.id}" }) { topic ->
                val eff = topic.effectiveStatus(AcademicDateUtils.todayEpochDay())
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = topic.topicTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${topic.subjectName} • Scheduled ${AcademicDateUtils.formatEpochDay(topic.scheduledDateEpochDay, "dd MMM")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusTag(
                            label = eff.label,
                            containerColor = if (eff == ScheduleTopicStatus.OVERDUE) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            contentColor = if (eff == ScheduleTopicStatus.OVERDUE) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                    }
                }
            }
        }

        // Daily Theory Test Marks (AI Provisional vs Admin Approved clearly labeled)
        item {
            SectionTitleRow(
                icon = Icons.Filled.Assignment,
                title = "Daily Theory Test Participation & Marks"
            )
        }
        if (snapshot.dailyTestRecords.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No daily theory tests submitted yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(snapshot.dailyTestRecords.take(8), key = { it.submissionId }) { record ->
                AssessmentMarkCard(
                    record = record,
                    onInspectPublishedPaper = { onOpenPostTestReview(record.submissionId) }
                )
            }
        }

        // Formal Examination Marks
        item {
            SectionTitleRow(
                icon = Icons.Filled.Shield,
                title = "Formal Examinations & Published Marks"
            )
        }
        if (snapshot.formalExamRecords.isEmpty() && snapshot.upcomingFormalExams.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No formal examinations scheduled or completed yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(snapshot.formalExamRecords, key = { it.submissionId }) { record ->
                AssessmentMarkCard(
                    record = record,
                    onInspectPublishedPaper = { onOpenPostTestReview(record.submissionId) }
                )
            }
            items(snapshot.upcomingFormalExams.take(5), key = { it.examId }) { exam ->
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = exam.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${exam.subjectName} • ${AcademicDateUtils.formatEpochDay(exam.examDateEpochDay, "dd MMM yyyy")} • Max ${exam.maxMarks} marks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusTag(
                            label = exam.lifecycleState.label,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Subject-Wise Progress Summary
        if (snapshot.analytics.subjectProgressList.isNotEmpty()) {
            item {
                SectionTitleRow(
                    icon = Icons.Filled.Analytics,
                    title = "Subject-Wise Syllabus Progress"
                )
            }
            items(snapshot.analytics.subjectProgressList, key = { it.subjectName }) { subj ->
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = subj.subjectName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${subj.completedTopics}/${subj.totalTopics} (${subj.completionPercent}%)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (subj.completionPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Admin-Approved Avg: ${subj.averageApprovedPercent?.let { "$it%" } ?: "—"}  •  AI Provisional Avg: ${subj.averageAiProvisionalPercent?.let { "$it%" } ?: "—"}  •  Overdue: ${subj.overdueTopics}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ParentAnalyticsTab(snapshot: ParentMonitoringSnapshot) {
    val analytics = snapshot.analytics

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Explicit AI Provisional vs Admin Approved Distinction Card
        item {
            MedAsSurfaceCard {
                Text(
                    text = "Admin-Approved vs. AI Provisional Marks",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Official Admin-Approved marks are finalized by faculty. AI Provisional marks are preliminary automated estimates awaiting administrator verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "ADMIN APPROVED",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = analytics.averageApprovedPercent?.let { "$it%" } ?: "—",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${analytics.approvedAssessmentsCount} published",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "AI PROVISIONAL",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = analytics.averageAiProvisionalPercent?.let { "$it%" } ?: "—",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${analytics.aiProvisionalAssessmentsCount} awaiting review",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val delta = analytics.improvementDeltaPercent
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if ((delta ?: 0) >= 0) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                            contentDescription = null,
                            tint = if ((delta ?: 0) >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                delta == null -> "Week-over-Week Trend: Establishing baseline"
                                delta > 0 -> "Improvement: +$delta% vs previous week"
                                delta < 0 -> "Decline: $delta% vs previous week"
                                else -> "Steady performance (0% change)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Syllabus ${analytics.syllabusCompletionPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 7-Day Daily Progress Bar Chart
        item {
            MedAsSurfaceCard {
                Text(
                    text = "7-Day Academic Activity & Test Participation",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    analytics.dailyActivityPoints.forEach { pt ->
                        val ratio = if (pt.assignedTopics > 0) {
                            (pt.completedTopics.toFloat() / pt.assignedTopics.toFloat()).coerceIn(0.08f, 1f)
                        } else if (pt.dailyTestParticipated) 0.5f else 0.08f

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = pt.scorePercent?.let { "$it%" } ?: "${pt.completedTopics}/${pt.assignedTopics}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pt.isApprovedScore) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height((72f * ratio).dp)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(
                                        when {
                                            pt.isApprovedScore -> MaterialTheme.colorScheme.primary
                                            pt.dailyTestParticipated -> MaterialTheme.colorScheme.tertiary
                                            pt.completedTopics > 0 -> MaterialTheme.colorScheme.secondary
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                            )
                            Text(
                                text = pt.dateLabel.take(3),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Subject-Wise Score Trends
        item {
            Text(
                text = "Subject-Wise Score Trends & Syllabus Completion",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(analytics.subjectProgressList, key = { "an_${it.subjectName}" }) { subj ->
            MedAsSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = subj.subjectName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    subj.trendDeltaPercent?.let { delta ->
                        StatusTag(
                            label = if (delta >= 0) "+$delta% trend" else "$delta% trend",
                            containerColor = if (delta >= 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (delta >= 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Syllabus: ${subj.completionPercent}% (${subj.completedTopics}/${subj.totalTopics})  •  Approved: ${subj.averageApprovedPercent?.let { "$it%" } ?: "—"}  •  AI Provisional: ${subj.averageAiProvisionalPercent?.let { "$it%" } ?: "—"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (subj.recentScoreTrend.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Recent Scores: ${subj.recentScoreTrend.joinToString(" → ") { "$it%" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Weak Topics & Repeated Mistakes
        item {
            MedAsSurfaceCard {
                Text(
                    text = "Weak Topics & Repeated Evaluation Mistakes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                if (analytics.weakTopics.isEmpty() && analytics.repeatedMistakes.isEmpty()) {
                    Text(
                        text = "No weak topics or recurring evaluation mistakes detected yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (analytics.weakTopics.isNotEmpty()) {
                        Text(
                            text = "Weak / Overdue Topics",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                        analytics.weakTopics.forEach { item ->
                            Text("• $item", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (analytics.repeatedMistakes.isNotEmpty()) {
                        Text(
                            text = "Repeated Mistakes / Missing Rubric Points",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        analytics.repeatedMistakes.forEach { gap ->
                            Text("• $gap", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentWeeklyReportTab(
    snapshot: ParentMonitoringSnapshot,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit
) {
    val report = snapshot.weeklyReport
    val completionPct = if (report.assignedTopicsCount > 0) {
        (report.completedTopicsCount * 100) / report.assignedTopicsCount
    } else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MedAsSurfaceCard {
                Text(
                    text = "Automated Weekly Academic Report",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${report.weekLabel} • ${report.studentName} (${report.studentCode})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSavePdf,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save PDF")
                    }
                    OutlinedButton(
                        onClick = onSharePdf,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share PDF")
                    }
                }
            }
        }

        item {
            MedAsSurfaceCard {
                Text(
                    text = "Weekly Performance Summary",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                ReportMetricLine("Assigned vs. Completed Topics", "${report.completedTopicsCount} / ${report.assignedTopicsCount} ($completionPct%)")
                ReportMetricLine("Overdue / Missed Topics", "${report.overdueTopicsCount}")
                ReportMetricLine("Daily Theory Tests Participated", "${report.dailyTestsParticipated}")
                ReportMetricLine("Formal Exams Participated", "${report.formalExamsParticipated}")
                ReportMetricLine("Missed Tests / Exams", "${report.missedTestsCount}")
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                ReportMetricLine(
                    "Admin-Approved Average Marks",
                    report.averageApprovedScorePercent?.let { "$it%" } ?: "Pending Admin Approval"
                )
                ReportMetricLine(
                    "AI Provisional Average (Unapproved)",
                    report.averageAiProvisionalScorePercent?.let { "$it%" } ?: "None"
                )
                ReportMetricLine(
                    "Change vs. Previous Week",
                    report.improvementDeltaPercent?.let { if (it >= 0) "+$it%" else "$it%" } ?: "Baseline week"
                )
                ReportMetricLine(
                    "Examination Readiness",
                    "${report.examReadinessScore}% — ${report.examReadinessLabel}"
                )
            }
        }

        item {
            MedAsSurfaceCard {
                Text(
                    text = "Recommended Revision Areas",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                report.recommendedRevisionAreas.forEachIndexed { idx, rec ->
                    Text(
                        text = "${idx + 1}. $rec",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }

        if (report.missedTopicsTitles.isNotEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "Missed / Overdue Activities This Week",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(6.dp))
                    report.missedTopicsTitles.forEach { title ->
                        Text("• $title", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentAlertsAndPrefsTab(
    snapshot: ParentMonitoringSnapshot,
    prefs: ParentNotificationPreferences,
    onUpdatePrefs: (ParentNotificationPreferences) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitleRow(
                icon = Icons.Filled.Notifications,
                title = "Academic Alerts (${snapshot.notifications.size})"
            )
        }
        if (snapshot.notifications.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No alerts for your enabled notification categories right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(snapshot.notifications, key = { it.id }) { alert ->
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = alert.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = AcademicDateUtils.formatDateTime(alert.timestampEpochMs, "dd MMM, hh:mm a"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = alert.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Configurable Notification Preferences",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            MedAsSurfaceCard {
                PreferenceToggleRow(
                    category = ParentNotificationCategory.DAILY_SCHEDULE_COMPLETED,
                    checked = prefs.dailyScheduleCompleted,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(dailyScheduleCompleted = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                PreferenceToggleRow(
                    category = ParentNotificationCategory.DAILY_TEST_SUBMITTED,
                    checked = prefs.dailyTestSubmitted,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(dailyTestSubmitted = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                PreferenceToggleRow(
                    category = ParentNotificationCategory.FORMAL_EXAM_COMPLETED,
                    checked = prefs.formalExamCompleted,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(formalExamCompleted = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                PreferenceToggleRow(
                    category = ParentNotificationCategory.RESULTS_PUBLISHED,
                    checked = prefs.resultsPublished,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(resultsPublished = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                PreferenceToggleRow(
                    category = ParentNotificationCategory.MISSED_TESTS,
                    checked = prefs.missedTests,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(missedTests = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                PreferenceToggleRow(
                    category = ParentNotificationCategory.OVERDUE_TOPICS,
                    checked = prefs.overdueTopics,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(overdueTopics = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                PreferenceToggleRow(
                    category = ParentNotificationCategory.WEEKLY_REPORT_AVAILABLE,
                    checked = prefs.weeklyReportAvailable,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(weeklyReportAvailable = it)) }
                )
            }
        }
    }
}

@Composable
private fun ParentAdminChatTab(
    snapshot: ParentMonitoringSnapshot,
    messages: List<ParentAdminMessage>,
    isSubmitting: Boolean,
    onSendMessage: (String, String) -> Unit
) {
    var subjectText by remember { mutableStateOf("") }
    var messageBody by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                MedAsSurfaceCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                text = "Secure Parent–Administrator Channel",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Scoped to ${snapshot.studentProfile.fullName} (${snapshot.studentProfile.studentCode}). All messages are logged for academic governance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (messages.isEmpty()) {
                item {
                    MedAsSurfaceCard {
                        Text(
                            text = "No messages yet. Send an academic question or concern to the Administrator below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(messages, key = { it.messageId }) { msg ->
                    val isAdminSender = msg.senderRole == MedAsUserRole.ADMIN
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isAdminSender) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            }
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isAdminSender) "Admin • ${msg.senderName}" else "You (${msg.senderName})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAdminSender) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = AcademicDateUtils.formatDateTime(msg.createdAtEpochMs, "dd MMM, hh:mm a"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (msg.subject.isNotBlank()) {
                                Text(
                                    text = msg.subject,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = msg.body,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        // Message Composer
        Surface(
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = subjectText,
                    onValueChange = { subjectText = it },
                    label = { Text("Subject (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = messageBody,
                        onValueChange = { messageBody = it },
                        label = { Text("Write concern or academic question...") },
                        maxLines = 3,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onSendMessage(subjectText, messageBody)
                            subjectText = ""
                            messageBody = ""
                        },
                        enabled = messageBody.isNotBlank() && !isSubmitting
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Message")
                    }
                }
            }
        }
    }
}

@Composable
private fun AssessmentMarkCard(
    record: ParentAssessmentRecord,
    onInspectPublishedPaper: (() -> Unit)? = null
) {
    val isApproved = record.markStatus == ParentMarkStatus.ADMIN_APPROVED_PUBLISHED
    val scoreDisplay = if (isApproved) {
        "${formatMarks(record.finalApprovedMarks ?: 0.0)} / ${record.maxMarks} (${record.effectivePercentage ?: 0}%)"
    } else {
        "Submitted • Pending Official Admin Publication"
    }

    MedAsSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.assessmentTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${record.subjectName} • ${AcademicDateUtils.formatEpochDay(record.scheduledDateEpochDay, "dd MMM yyyy")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusTag(
                label = if (isApproved) "Admin Published" else "Pending Publication",
                containerColor = if (isApproved) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (isApproved) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isApproved) "Official Published Score: $scoreDisplay" else scoreDisplay,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (isApproved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isApproved && record.adminRemarks.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Faculty Remarks: ${record.adminRemarks}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isApproved && onInspectPublishedPaper != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onInspectPublishedPaper,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("View Answer Paper & Mistake Analysis")
            }
        }
    }
}

@Composable
private fun RedeemInvitationDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, ParentRelationship) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf(ParentRelationship.GUARDIAN) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link Another Student") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the single-use invitation code issued by the Administrator for your student.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Invitation Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ParentRelationship.entries.forEach { rel ->
                        FilterChip(
                            selected = relationship == rel,
                            onClick = { relationship = rel },
                            label = { Text(rel.displayLabel) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(code, relationship) },
                enabled = code.trim().length >= 12 && !isSubmitting
            ) {
                Text("Submit Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PreferenceToggleRow(
    category: ParentNotificationCategory,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = category.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = category.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SectionTitleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun KpiMiniBox(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReportMetricLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun StatusTag(
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ParentDailyReviewsTab(
    summaries: List<DailyAcademicReviewSummary>,
    isSubmitting: Boolean,
    onSubmitReview: (academicEpochDay: Long, starRating: Int, feedback: String) -> Unit
) {
    val pendingList = summaries.filter {
        it.gateStatus == DailyReviewGateStatus.PENDING_PARENT_REVIEW ||
            it.gateStatus == DailyReviewGateStatus.GRACE_PERIOD_EXPIRED
    }
    val completedList = summaries.filter { it.submittedReview != null }
    val overriddenList = summaries.filter {
        it.submittedReview == null && it.gateStatus == DailyReviewGateStatus.ADMIN_OVERRIDDEN
    }
    val inProgressDays = summaries.filter { it.gateStatus == DailyReviewGateStatus.NOT_READY }.take(3)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            ) {
                Text(
                    text = "Mandatory Daily Satisfaction Review",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "After your student finishes today's mandatory topics and submits the daily theory test, review their actual progress below and submit a 1–5 star satisfaction rating. Your rating unlocks the next day's schedule immediately and never alters academic marks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Pending Daily Reviews requiring guardian rating
        item {
            Text(
                text = "Pending Reviews (${pendingList.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        if (pendingList.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No daily reviews awaiting your submission right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(pendingList, key = { "pending_${it.academicEpochDay}" }) { summary ->
                PendingDailyReviewCard(
                    summary = summary,
                    isSubmitting = isSubmitting,
                    onSubmit = { stars, feedback ->
                        onSubmitReview(summary.academicEpochDay, stars, feedback)
                    }
                )
            }
        }

        // 2. Active days still awaiting student completion
        if (inProgressDays.isNotEmpty()) {
            item {
                Text(
                    text = "In Progress (Awaiting Student Completion)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(inProgressDays, key = { "notready_${it.academicEpochDay}" }) { summary ->
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AcademicDateUtils.formatEpochDay(summary.academicEpochDay),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusTag(
                            label = "In Progress",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    ReportMetricLine(
                        "Mandatory Topics",
                        "${summary.mandatoryCompleted}/${summary.mandatoryTotal} completed"
                    )
                    ReportMetricLine(
                        "Daily Theory Test",
                        if (summary.dailyTestSubmitted) "Submitted" else "Not Submitted Yet"
                    )
                    Text(
                        text = "Review unlocks once the student completes all mandatory topics and submits the daily theory test.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 3. Admin-Overridden Days (when grace period lapsed)
        if (overriddenList.isNotEmpty()) {
            item {
                Text(
                    text = "Admin-Overridden Schedule Unlocks (${overriddenList.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(overriddenList, key = { "ovr_${it.academicEpochDay}" }) { summary ->
                MedAsSurfaceCard(borderColor = MaterialTheme.colorScheme.tertiary) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AcademicDateUtils.formatEpochDay(summary.academicEpochDay),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        StatusTag(
                            label = "Admin Override",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = "Next day unlocked by ${summary.nextDayUnlockControl?.overrideByAdminName.orEmpty().ifBlank { "Administrator" }}: ${summary.nextDayUnlockControl?.overrideReason.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4. Submitted Daily Review History
        item {
            Text(
                text = "Daily Review History (${completedList.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        if (completedList.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No daily satisfaction reviews submitted yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(completedList, key = { "hist_${it.academicEpochDay}" }) { summary ->
                val review = summary.submittedReview ?: return@items
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AcademicDateUtils.formatEpochDay(review.academicEpochDay),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "By ${review.parentName} (${review.parentRelationship.displayLabel}) • ${AcademicDateUtils.formatDateTime(review.submittedAtEpochMs, "dd MMM, hh:mm a")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusTag(
                            label = "${review.starRating} / 5 ★",
                            containerColor = if (review.isLowRating) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (review.isLowRating) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (star in 1..5) {
                            Icon(
                                imageVector = if (star <= review.starRating) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (star <= review.starRating) Color(0xFFD97706) else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    ReportMetricLine("Topics Completed", "${summary.topicsCompleted}/${summary.topicsTotal}")
                    summary.publishedScoreSummary?.let { pub ->
                        ReportMetricLine("Official Result", pub)
                    }
                    if (review.feedback.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Feedback: \"${review.feedback}\"",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (review.isLowRating) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (review.adminLowRatingReviewed) {
                                "Admin Follow-Up Completed: ${review.adminLowRatingReviewNote}"
                            } else {
                                "Low rating flagged for Administrator review & academic follow-up."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (review.isAdminCorrected) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Audited Admin Correction (Original: ${review.originalStarRating ?: "-"}★): ${review.correctionReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingDailyReviewCard(
    summary: DailyAcademicReviewSummary,
    isSubmitting: Boolean,
    onSubmit: (starRating: Int, feedback: String) -> Unit
) {
    var selectedStars by remember(summary.academicEpochDay) { mutableIntStateOf(0) }
    var feedback by remember(summary.academicEpochDay) { mutableStateOf("") }

    MedAsSurfaceCard(
        borderColor = if (summary.graceExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AcademicDateUtils.formatEpochDay(summary.academicEpochDay),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${summary.studentName} (${summary.studentCode})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusTag(
                label = if (summary.graceExpired) "Grace Expired" else "Review Pending",
                containerColor = if (summary.graceExpired) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = if (summary.graceExpired) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Actual Daily Academic Summary",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        ReportMetricLine("Mandatory Topics", "${summary.mandatoryCompleted}/${summary.mandatoryTotal} completed")
        ReportMetricLine("All Scheduled Topics", "${summary.topicsCompleted}/${summary.topicsTotal} completed")
        ReportMetricLine("Daily Theory Test", "${summary.dailyTestTitle} — Submitted")
        summary.dailyTestSubmittedAtEpochMs?.let { ts ->
            ReportMetricLine("Submitted At", AcademicDateUtils.formatDateTime(ts, "dd MMM, hh:mm a"))
        }
        ReportMetricLine(
            "Published Marks",
            summary.publishedScoreSummary ?: "Awaiting Admin publication (unpublished AI drafts hidden)"
        )
        if (summary.topicSummaries.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            summary.topicSummaries.take(5).forEach { line ->
                Text(
                    text = "• $line",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        summary.graceDeadlineEpochMs?.let { deadline ->
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (summary.graceExpired) {
                    "Grace period elapsed — Admin notified for override. You may still submit your review now."
                } else {
                    "Grace deadline: ${AcademicDateUtils.formatDateTime(deadline, "dd MMM, hh:mm a")}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (summary.graceExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Rate Today's Academic Satisfaction (1–5 Stars) *",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (star in 1..5) {
                IconButton(onClick = { selectedStars = star }) {
                    Icon(
                        imageVector = if (star <= selectedStars) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "$star Star",
                        modifier = Modifier.size(32.dp),
                        tint = if (star <= selectedStars) Color(0xFFD97706) else MaterialTheme.colorScheme.outline
                    )
                }
            }
            if (selectedStars > 0) {
                Text(
                    text = "$selectedStars / 5",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (selectedStars in 1..2) {
            Text(
                text = "Low ratings notify the Administrator for academic support. They never reduce marks or block tomorrow's schedule.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = feedback,
            onValueChange = { feedback = it },
            label = { Text("Optional Written Feedback for Student / Admin") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onSubmit(selectedStars, feedback) },
            enabled = selectedStars in 1..5 && !isSubmitting,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isSubmitting) "Submitting..." else "Submit Review & Unlock Next Day")
        }
    }
}

