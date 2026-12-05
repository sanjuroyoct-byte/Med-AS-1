package com.example.ui.parent

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.AdminSatisfactionAnalytics
import com.example.domain.model.DailyAcademicReviewSummary
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.ParentAdminMessage
import com.example.domain.model.ParentDailyReview
import com.example.domain.model.ParentInvitationStatus
import com.example.domain.model.ParentLinkRequestStatus
import com.example.domain.model.ParentStudentLink
import com.example.domain.model.ParentStudentLinkStatus
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar

@Composable
fun AdminParentManagementScreen(
    viewModel: AdminParentManagementViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddStudentDialog by remember { mutableStateOf(false) }
    var revokeTargetLink by remember { mutableStateOf<ParentStudentLink?>(null) }
    var replyTargetMessage by remember { mutableStateOf<ParentAdminMessage?>(null) }
    var overrideTargetSummary by remember { mutableStateOf<DailyAcademicReviewSummary?>(null) }
    var lowRatingAckTarget by remember { mutableStateOf<ParentDailyReview?>(null) }
    var correctReviewTarget by remember { mutableStateOf<ParentDailyReview?>(null) }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = "Parent / Guardian Governance",
                subtitle = "Invitations, Approvals, Revocation & Messaging",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (state.adminAccess.isAdmin) {
                        IconButton(onClick = { showAddStudentDialog = true }) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = "Register Student")
                        }
                        IconButton(onClick = { viewModel.syncNow() }) {
                            Icon(Icons.Filled.Sync, contentDescription = "Sync Parent Records")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (!state.adminAccess.isAdmin) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MedAsSurfaceCard {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Administrator Access Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Generating parent invitations, approving guardian relationships, and revoking parent accounts are restricted to verified Administrators.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onNavigateBack) { Text("Back") }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // One-time Plaintext Invitation Banner
            state.latestGeneratedInvitation?.let { generated ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Single-Use Invitation Code (Shown Once Only)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "${generated.invitation.studentName} (${generated.invitation.studentCode})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = generated.plaintextCode,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("MED SIGN Parent Invite", generated.plaintextCode))
                                }
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Code")
                            }
                            TextButton(onClick = { viewModel.dismissGeneratedInvitation() }) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            val pendingCount = state.linkRequests.count { it.status == ParentLinkRequestStatus.PENDING }
            val unreadParentMsgs = state.messages.count { it.senderRole == MedAsUserRole.PARENT && !it.isReadByAdmin }
            val satAlerts = state.satisfactionAnalytics.unreviewedLowRatingsCount + state.satisfactionAnalytics.pendingReviewsCount

            val tabs = listOf(
                "Invitations (${state.students.size})",
                "Approvals ($pendingCount)",
                "Guardians (${state.links.count { it.status == ParentStudentLinkStatus.ACTIVE }})",
                if (satAlerts > 0) "Satisfaction ($satAlerts)" else "Satisfaction",
                "Inbox ($unreadParentMsgs)",
                "Audit Logs"
            )

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1) }
                    )
                }
            }

            when (selectedTab) {
                // TAB 0: Students & Invitations
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Registered Students",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(onClick = { showAddStudentDialog = true }) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Student")
                            }
                        }
                    }
                    if (state.students.isEmpty()) {
                        item {
                            MedAsSurfaceCard {
                                Text(
                                    text = "No students registered yet. Students are automatically registered when they open the app, or you can register one manually.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(state.students, key = { it.studentUid }) { student ->
                            val guardianCount = state.links.count {
                                it.studentUid == student.studentUid && it.status == ParentStudentLinkStatus.ACTIVE
                            }
                            MedAsSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = student.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${student.studentCode} • ${student.academicYearLabel} • $guardianCount linked guardian(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = { viewModel.generateInvitation(student.studentUid) },
                                        enabled = !state.isBusy
                                    ) {
                                        Icon(Icons.Filled.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Invite")
                                    }
                                }
                            }
                        }
                    }

                    if (state.invitations.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Issued Invitations (SHA-256 Hashed • 24h TTL)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(state.invitations, key = { it.invitationId }) { inv ->
                            val effStatus = inv.effectiveStatus()
                            MedAsSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${inv.studentName} • ${inv.codeHint}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Status: ${effStatus.displayLabel} • Expires ${AcademicDateUtils.formatDateTime(inv.expiresAtEpochMs, "dd MMM, hh:mm a")}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (effStatus == ParentInvitationStatus.ACTIVE) {
                                        TextButton(
                                            onClick = { viewModel.revokeInvitation(inv.invitationId, "Revoked by Admin") }
                                        ) {
                                            Text("Revoke", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 1: Link Verification Requests
                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.linkRequests.isEmpty()) {
                        item {
                            MedAsSurfaceCard {
                                Text(
                                    text = "No parent linking verification requests yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(state.linkRequests, key = { it.requestId }) { req ->
                            MedAsSurfaceCard {
                                Text(
                                    text = "${req.parentName} (${req.relationship.displayLabel}) → ${req.studentName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Verified Contact: ${req.parentVerifiedContact} (${req.parentAuthProvider.name})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Student: ${req.studentName} • Student ID: ${req.studentCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Declared Relationship: ${req.relationship.displayLabel} • Invitation: ${req.invitationCodeHint} (${req.invitationId})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Status: ${req.status.displayLabel} • Requested ${AcademicDateUtils.formatDateTime(req.requestedAtEpochMs, "dd MMM yyyy, hh:mm a")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (req.status == ParentLinkRequestStatus.PENDING) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { viewModel.reviewLinkRequest(req.requestId, true, "Verified by Administrator") },
                                            enabled = !state.isBusy
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Approve Link")
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.reviewLinkRequest(req.requestId, false, "Relationship could not be verified") },
                                            enabled = !state.isBusy
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reject")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 2: Active & Revoked Guardian Links (Multi-guardian per student)
                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.links.isEmpty()) {
                        item {
                            MedAsSurfaceCard {
                                Text(
                                    text = "No guardian-student links established yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(state.links, key = { it.linkId }) { link ->
                            val isActive = link.status == ParentStudentLinkStatus.ACTIVE
                            MedAsSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${link.parentName} (${link.relationship.displayLabel})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Student: ${link.studentName} (${link.studentCode})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = "Contact: ${link.parentVerifiedContact} • Status: ${link.status.displayLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                        )
                                        if (!isActive && link.revokeReason.isNotBlank()) {
                                            Text(
                                                text = "Revocation Reason: ${link.revokeReason}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    if (isActive) {
                                        OutlinedButton(
                                            onClick = { revokeTargetLink = link },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            )
                                        ) {
                                            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Revoke")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 3: Daily Satisfaction Reviews, Low Ratings, Grace Policy & Overrides
                3 -> AdminSatisfactionDashboardTab(
                    analytics = state.satisfactionAnalytics,
                    isBusy = state.isBusy,
                    onSavePolicy = { graceHours, lowThresh ->
                        viewModel.updateReviewPolicy(graceHours, lowThresh)
                    },
                    onRequestOverride = { summary -> overrideTargetSummary = summary },
                    onRequestLowRatingAck = { review -> lowRatingAckTarget = review },
                    onRequestCorrection = { review -> correctReviewTarget = review }
                )

                // TAB 4: Parent–Admin Messaging Inbox
                4 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.messages.isEmpty()) {
                        item {
                            MedAsSurfaceCard {
                                Text(
                                    text = "No parent-administrator messages yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(state.messages, key = { it.messageId }) { msg ->
                            MedAsSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${msg.senderName} (${msg.senderRole.name})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (msg.senderRole == MedAsUserRole.PARENT) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        }
                                    )
                                    Text(
                                        text = AcademicDateUtils.formatDateTime(msg.createdAtEpochMs, "dd MMM, hh:mm a"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Re: ${msg.studentName} • ${msg.subject}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = msg.body,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (msg.senderRole == MedAsUserRole.PARENT) {
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedButton(onClick = { replyTargetMessage = msg }) {
                                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Reply to Guardian")
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 5: Immutable Access Audit Logs
                5 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.auditLogs.isEmpty()) {
                        item {
                            MedAsSurfaceCard {
                                Text(
                                    text = "No security audit events recorded yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(state.auditLogs, key = { it.logId }) { log ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = log.action,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = AcademicDateUtils.formatDateTime(log.timestampEpochMs, "dd MMM, hh:mm a"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${log.actorRole.name} • ${log.details}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddStudentDialog) {
        RegisterStudentDialog(
            onDismiss = { showAddStudentDialog = false },
            onSave = { uid, code, name, email, year, college ->
                viewModel.registerStudent(uid, code, name, email, year, college)
                showAddStudentDialog = false
            }
        )
    }

    revokeTargetLink?.let { target ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { revokeTargetLink = null },
            title = { Text("Revoke Guardian Access") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Immediately revoke ${target.parentName}'s access to ${target.studentName}'s academic records?",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Audit Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.revokeParentLink(target.linkId, reason.ifBlank { "Revoked by Administrator" })
                        revokeTargetLink = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Revoke Access")
                }
            },
            dismissButton = {
                TextButton(onClick = { revokeTargetLink = null }) { Text("Cancel") }
            }
        )
    }

    replyTargetMessage?.let { target ->
        var replyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replyTargetMessage = null },
            title = { Text("Reply to ${target.parentName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Student: ${target.studentName} • Subject: ${target.subject}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    HorizontalDivider()
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("Administrator Response") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.replyToParent(
                            parentUid = target.parentUid,
                            studentUid = target.studentUid,
                            subject = "Re: ${target.subject}",
                            body = replyText
                        )
                        replyTargetMessage = null
                    },
                    enabled = replyText.isNotBlank()
                ) {
                    Text("Send Reply")
                }
            },
            dismissButton = {
                TextButton(onClick = { replyTargetMessage = null }) { Text("Cancel") }
            }
        )
    }

    // Authorized Admin Override Dialog for Pending / Grace-Expired Daily Reviews
    overrideTargetSummary?.let { target ->
        var reason by remember(target.studentUid, target.academicEpochDay) {
            mutableStateOf(
                if (target.graceExpired) "Parent did not respond within grace period; unlocking next-day schedule" else ""
            )
        }
        val nextDay = target.academicEpochDay + 1L
        AlertDialog(
            onDismissRequest = { overrideTargetSummary = null },
            title = { Text("Grant Authorized Schedule Override") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Unlock ${AcademicDateUtils.formatEpochDay(nextDay)} for ${target.studentName} (${target.studentCode}) so academic progress is not blocked.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Mandatory Audit Reason *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.grantScheduleOverride(
                            studentUid = target.studentUid,
                            targetEpochDay = nextDay,
                            reason = reason
                        )
                        overrideTargetSummary = null
                    },
                    enabled = reason.trim().isNotBlank()
                ) {
                    Text("Unlock Schedule")
                }
            },
            dismissButton = {
                TextButton(onClick = { overrideTargetSummary = null }) { Text("Cancel") }
            }
        )
    }

    // Admin Low-Rating Follow-Up Acknowledgement Dialog
    lowRatingAckTarget?.let { review ->
        var note by remember(review.reviewId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { lowRatingAckTarget = null },
            title = { Text("Acknowledge Low Satisfaction Rating") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${review.starRating}/5 ★ by ${review.parentName} for ${review.studentName} (${AcademicDateUtils.formatEpochDay(review.academicEpochDay)})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (review.feedback.isNotBlank()) {
                        Text("Guardian Feedback: \"${review.feedback}\"", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Admin Action / Follow-Up Note *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.acknowledgeLowRating(review.reviewId, note)
                        lowRatingAckTarget = null
                    },
                    enabled = note.trim().isNotBlank()
                ) {
                    Text("Mark Reviewed")
                }
            },
            dismissButton = {
                TextButton(onClick = { lowRatingAckTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Audited Admin Review Correction Dialog
    correctReviewTarget?.let { review ->
        var newStars by remember(review.reviewId) { mutableIntStateOf(review.starRating) }
        var newFeedback by remember(review.reviewId) { mutableStateOf(review.feedback) }
        var reason by remember(review.reviewId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { correctReviewTarget = null },
            title = { Text("Audited Review Correction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Original rating (${review.originalStarRating ?: review.starRating}/5 ★) is preserved in the audit trail.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (star in 1..5) {
                            IconButton(onClick = { newStars = star }) {
                                Icon(
                                    imageVector = if (star <= newStars) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "$star Star",
                                    tint = if (star <= newStars) Color(0xFFD97706) else MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newFeedback,
                        onValueChange = { newFeedback = it },
                        label = { Text("Corrected Feedback") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Correction Audit Reason (Required) *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.correctParentReview(
                            reviewId = review.reviewId,
                            newStarRating = newStars,
                            newFeedback = newFeedback,
                            reason = reason
                        )
                        correctReviewTarget = null
                    },
                    enabled = newStars in 1..5 && reason.trim().isNotBlank()
                ) {
                    Text("Save Correction")
                }
            },
            dismissButton = {
                TextButton(onClick = { correctReviewTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminSatisfactionDashboardTab(
    analytics: AdminSatisfactionAnalytics,
    isBusy: Boolean,
    onSavePolicy: (gracePeriodHours: Int, lowRatingThreshold: Int) -> Unit,
    onRequestOverride: (DailyAcademicReviewSummary) -> Unit,
    onRequestLowRatingAck: (ParentDailyReview) -> Unit,
    onRequestCorrection: (ParentDailyReview) -> Unit
) {
    var graceInput by remember(analytics.policy.gracePeriodHours) {
        mutableStateOf(analytics.policy.gracePeriodHours.toString())
    }
    var lowThresholdInput by remember(analytics.policy.lowRatingThreshold) {
        mutableStateOf(analytics.policy.lowRatingThreshold.toString())
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Satisfaction KPI Overview
        item {
            MedAsSurfaceCard {
                Text(
                    text = "Parent Satisfaction & Participation Overview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminMetricTile(
                        label = "Participation",
                        value = "${analytics.parentParticipationPercent}%",
                        sub = "${analytics.submittedReviewsCount}/${analytics.totalEligibleReviewDays} days",
                        modifier = Modifier.weight(1f)
                    )
                    AdminMetricTile(
                        label = "Avg Rating",
                        value = if (analytics.submittedReviewsCount > 0) "${analytics.averageSatisfactionRating}★" else "—",
                        sub = "${analytics.submittedReviewsCount} reviews",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminMetricTile(
                        label = "Low Ratings",
                        value = "${analytics.lowRatingsCount}",
                        sub = "${analytics.unreviewedLowRatingsCount} unreviewed",
                        modifier = Modifier.weight(1f)
                    )
                    AdminMetricTile(
                        label = "Pending",
                        value = "${analytics.pendingReviewsCount}",
                        sub = "${analytics.graceExpiredCount} grace expired",
                        modifier = Modifier.weight(1f)
                    )
                    AdminMetricTile(
                        label = "Overrides",
                        value = "${analytics.adminOverridesCount}",
                        sub = "Audited unlocks",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Configurable Grace Period & Low-Rating Alert Policy
        item {
            MedAsSurfaceCard {
                Text(
                    text = "Grace Period & Alert Policy",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Configure how long parents have before Admin is notified for an override, and which star ratings trigger Admin review.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = graceInput,
                        onValueChange = { graceInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Grace Hours (1-72)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lowThresholdInput,
                        onValueChange = { lowThresholdInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Low Alert <= Stars (1-3)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val h = graceInput.toIntOrNull()?.coerceIn(1, 72) ?: 12
                        val t = lowThresholdInput.toIntOrNull()?.coerceIn(1, 3) ?: 2
                        onSavePolicy(h, t)
                    },
                    enabled = !isBusy
                ) {
                    Text("Save Review Policy")
                }
            }
        }

        // 3. Feedback Trends & Star Distribution
        if (analytics.submittedReviewsCount > 0) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "Star Distribution & Daily Feedback Trends",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    for (star in 5 downTo 1) {
                        val cnt = analytics.ratingDistribution[star] ?: 0
                        val frac = if (analytics.submittedReviewsCount > 0) cnt.toFloat() / analytics.submittedReviewsCount else 0f
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("$star ★", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(32.dp))
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                            )
                            Text("$cnt", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(24.dp))
                        }
                    }
                    if (analytics.feedbackTrends.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(6.dp))
                        Text("Recent Daily Trends", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        analytics.feedbackTrends.takeLast(6).forEach { pt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(pt.dateLabel, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "Avg ${pt.averageRating}★ (${pt.reviewCount} review(s)${if (pt.lowRatingCount > 0) ", ${pt.lowRatingCount} low" else ""})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Pending & Grace-Expired Reviews (Admin Override Queue)
        item {
            Text(
                text = "Pending Reviews & Override Queue (${analytics.pendingSummaries.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        if (analytics.pendingSummaries.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No pending parent reviews blocking next-day schedules.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(analytics.pendingSummaries, key = { "adm_pend_${it.studentUid}_${it.academicEpochDay}" }) { pending ->
                MedAsSurfaceCard(
                    borderColor = if (pending.graceExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pending.studentName} (${pending.studentCode})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Academic Day: ${AcademicDateUtils.formatEpochDay(pending.academicEpochDay)} • Topics ${pending.mandatoryCompleted}/${pending.mandatoryTotal} • Test Submitted",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (pending.graceExpired) {
                            Icon(Icons.Filled.Warning, contentDescription = "Grace Expired", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    pending.graceDeadlineEpochMs?.let { dl ->
                        Text(
                            text = if (pending.graceExpired) {
                                "GRACE EXPIRED (${AcademicDateUtils.formatDateTime(dl, "dd MMM, hh:mm a")}) — Admin override recommended."
                            } else {
                                "Grace deadline: ${AcademicDateUtils.formatDateTime(dl, "dd MMM, hh:mm a")}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pending.graceExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { onRequestOverride(pending) },
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Grant Admin Override")
                    }
                }
            }
        }

        // 5. Low Ratings Requiring Admin Review
        item {
            Text(
                text = "Low Satisfaction Alerts (${analytics.lowRatingReviews.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        if (analytics.lowRatingReviews.isEmpty()) {
            item {
                MedAsSurfaceCard {
                    Text(
                        text = "No low satisfaction ratings flagged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(analytics.lowRatingReviews, key = { "low_${it.reviewId}" }) { low ->
                MedAsSurfaceCard(
                    borderColor = if (!low.adminLowRatingReviewed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                ) {
                    Text(
                        text = "${low.starRating}/5 ★ — ${low.studentName} (${AcademicDateUtils.formatEpochDay(low.academicEpochDay)})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Guardian: ${low.parentName} (${low.parentRelationship.displayLabel})",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (low.feedback.isNotBlank()) {
                        Text("Feedback: \"${low.feedback}\"", style = MaterialTheme.typography.bodySmall)
                    }
                    if (low.adminLowRatingReviewed) {
                        Text(
                            text = "Reviewed: ${low.adminLowRatingReviewNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { onRequestLowRatingAck(low) },
                            enabled = !isBusy
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Acknowledge & Record Follow-Up")
                        }
                    }
                }
            }
        }

        // 6. All Submitted Reviews (Audited Correction Access)
        item {
            Text(
                text = "All Submitted Reviews (${analytics.allReviews.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(analytics.allReviews, key = { "all_${it.reviewId}" }) { rev ->
            MedAsSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${rev.studentName} • ${AcademicDateUtils.formatEpochDay(rev.academicEpochDay)} • ${rev.starRating}/5 ★",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "By ${rev.parentName} (${rev.parentRelationship.displayLabel})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { onRequestCorrection(rev) }, enabled = !isBusy) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Correct")
                    }
                }
                if (rev.feedback.isNotBlank()) {
                    Text(text = "\"${rev.feedback}\"", style = MaterialTheme.typography.bodySmall)
                }
                if (rev.isAdminCorrected) {
                    Text(
                        text = "Corrected from ${rev.originalStarRating ?: "-"}★ • Audit Reason: ${rev.correctionReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminMetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RegisterStudentDialog(
    onDismiss: () -> Unit,
    onSave: (uid: String, code: String, name: String, email: String, year: String, college: String) -> Unit
) {
    var uid by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("2nd MBBS") }
    var college by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register Student for Guardian Linking") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = uid, onValueChange = { uid = it }, label = { Text("Student Firebase UID") }, singleLine = true)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Roll / Student Code") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Academic Year") }, singleLine = true)
                OutlinedTextField(value = college, onValueChange = { college = it }, label = { Text("Medical College") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(uid, code, name, email, year, college) },
                enabled = uid.isNotBlank() && name.isNotBlank()
            ) {
                Text("Register")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
