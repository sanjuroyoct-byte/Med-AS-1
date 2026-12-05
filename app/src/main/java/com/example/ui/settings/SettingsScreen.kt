package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AdminAccessState
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.ThemeMode
import com.example.domain.model.UiState
import com.example.ui.auth.CloudSyncViewModel
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsPageHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.LocalMedAsColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    signedInEmail: String? = null,
    signedInDisplayName: String? = null,
    adminAccess: AdminAccessState? = null,
    onOpenMedSignAdmin: () -> Unit = {},
    onOpenAcademicAdmin: () -> Unit = {},
    onOpenParentPortal: () -> Unit = {},
    onOpenGuardianSharing: () -> Unit = {},
    onOpenAdminParentManagement: () -> Unit = {},
    onOpenCollegeExamPrep: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onReopenOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val cloudProfileState = cloudSyncViewModel?.cloudProfileState?.collectAsStateWithLifecycle()?.value
    val cloudSyncSummary = cloudSyncViewModel?.syncSummary?.collectAsStateWithLifecycle()?.value
    val snackbarHostState = remember { SnackbarHostState() }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.restoreBackup(uri)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(cloudSyncSummary?.statusMessage, cloudSyncSummary?.errorMessage) {
        val cloudMsg = cloudSyncSummary?.errorMessage ?: cloudSyncSummary?.statusMessage
        if (!cloudMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(cloudMsg)
            cloudSyncViewModel?.clearSyncStatus()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (val uiState = state) {
            is UiState.Loading -> LoadingStateView(modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> ErrorStateView(
                message = uiState.message,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .padding(20.dp)
            )

            is UiState.Success -> {
                val data = uiState.data
                val prefs = data.preferences

                var nameInput by remember(prefs.studentName) { mutableStateOf(prefs.studentName) }
                var uniInput by remember(prefs.universityName) { mutableStateOf(prefs.universityName) }
                var examLabelInput by remember(prefs.examCountdownLabel) {
                    mutableStateOf(prefs.examCountdownLabel)
                }

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        MedAsPageHeader(
                            title = "Profile & Settings",
                            subtitle = "Academic profile, study targets, appearance & offline backup"
                        )
                    }

                    // Student Academic Summary Card
                    item {
                        val extColors = LocalMedAsColors.current
                        val resolvedName = prefs.studentName.ifBlank { signedInDisplayName ?: "Medical Student" }
                        val initials = resolvedName.trim()
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercaseChar().toString() }
                            .ifBlank { "MS" }
                        val activeYearLabel = data.years.firstOrNull { it.id == prefs.activeYearId }?.shortLabel ?: "MBBS"

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = extColors.heroCardContainer),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(extColors.heroAccent.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initials,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = extColors.heroAccent
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = resolvedName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = extColors.heroOnPrimary
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            prefs.universityName.takeIf { it.isNotBlank() },
                                            signedInEmail?.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ").ifBlank { "MED SIGN Academic Workspace" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extColors.heroMutedInk
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusBadge(
                                            text = activeYearLabel,
                                            containerColor = extColors.heroPillSurface,
                                            contentColor = extColors.heroOnPrimary
                                        )
                                        StatusBadge(
                                            text = "${prefs.dailyTargetHours}h/day Goal",
                                            containerColor = extColors.heroAccent.copy(alpha = 0.2f),
                                            contentColor = extColors.heroAccent
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (cloudSyncViewModel != null) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDone,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Google Account & Cloud Sync",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    val accountLine = listOfNotNull(
                                        signedInDisplayName?.takeIf { it.isNotBlank() },
                                        signedInEmail?.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ").ifBlank { "Google Account Connected" }
                                    Text(
                                        text = accountLine,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val cloudStatusText = when (cloudProfileState) {
                                        is UiState.Loading -> "Connecting to Cloud Firestore..."
                                        is UiState.Error -> "Cloud status: ${cloudProfileState.message}"
                                        is UiState.Success -> {
                                            val syncedItems = cloudProfileState.data?.lastSyncedCount ?: 0L
                                            "Cloud Firestore active ($syncedItems synced study records in your account)."
                                        }
                                        null -> "Cloud sync ready."
                                    }
                                    Text(
                                        text = cloudStatusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (cloudSyncSummary?.errorMessage != null) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = cloudSyncSummary.errorMessage,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                cloudSyncViewModel.syncNow(preferCloudProfileIfPresent = false)
                                            },
                                            enabled = cloudSyncSummary?.isSyncing != true,
                                            modifier = Modifier.testTag("settings_cloud_sync_button")
                                        ) {
                                            if (cloudSyncSummary?.isSyncing == true) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Filled.CloudSync,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (cloudSyncSummary?.isSyncing == true) "Syncing..." else "Sync Now")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                cloudSyncViewModel.syncNow(preferCloudProfileIfPresent = true)
                                            },
                                            enabled = cloudSyncSummary?.isSyncing != true,
                                            modifier = Modifier.testTag("settings_cloud_restore_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CloudDownload,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Restore from Cloud")
                                        }
                                        OutlinedButton(
                                            onClick = onSignOut,
                                            modifier = Modifier.testTag("settings_sign_out_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Sign Out")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (adminAccess != null) {
                        item {
                            val localCtx = LocalContext.current
                            var uidCopied by remember { mutableStateOf(false) }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = if (adminAccess.isAdmin) "MED SIGN Admin & College Access" else "College & Guardian Access",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Text(
                                        text = "Role: ${adminAccess.statusNote} • UID: ${adminAccess.uid}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (adminAccess.isAdmin) {
                                        Button(
                                            onClick = onOpenAcademicAdmin,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("settings_academic_admin_button")
                                        ) {
                                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Switch to Dedicated Admin Portal")
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = onOpenCollegeExamPrep,
                                            modifier = Modifier.testTag("settings_college_prep_button")
                                        ) {
                                            Text("College Exam Prep")
                                        }
                                        if (adminAccess.isAdmin) {
                                            OutlinedButton(
                                                onClick = onOpenMedSignAdmin,
                                                modifier = Modifier.testTag("settings_medsign_admin_button")
                                            ) {
                                                Text("College & Faculty Admin")
                                            }
                                            OutlinedButton(
                                                onClick = onOpenAdminParentManagement,
                                                modifier = Modifier.testTag("settings_admin_parent_mgmt_button")
                                            ) {
                                                Text("Parent Invites & Governance")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onOpenGuardianSharing,
                                            modifier = Modifier.testTag("settings_guardian_sharing_button")
                                        ) {
                                            Text("Guardian Access & Privacy")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val cm = localCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("MED SIGN UID", adminAccess.uid))
                                                uidCopied = true
                                            },
                                            modifier = Modifier.testTag("settings_copy_uid_button")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (uidCopied) "UID Copied" else "Copy UID")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Profile Editor Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Student Profile",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { nameInput = it },
                                    label = { Text("Student Name") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_name_input")
                                )
                                OutlinedTextField(
                                    value = uniInput,
                                    onValueChange = { uniInput = it },
                                    label = { Text("University / College") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_university_input")
                                )
                                OutlinedTextField(
                                    value = examLabelInput,
                                    onValueChange = { examLabelInput = it },
                                    label = { Text("Upcoming Exam Target (e.g. Prof III - Jan)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_exam_input")
                                )
                                Button(
                                    onClick = {
                                        viewModel.saveProfile(nameInput, uniInput, examLabelInput)
                                    },
                                    modifier = Modifier.testTag("settings_save_profile_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Save,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.padding(4.dp))
                                    Text("Save Profile")
                                }
                            }
                        }
                    }

                    // Academic Year & Study Targets
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = "Academic Year & Exam Defaults",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    text = "Active MBBS Year",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    data.years.forEach { year ->
                                        FilterChip(
                                            selected = year.id == prefs.activeYearId,
                                            onClick = { viewModel.selectActiveYear(year.id) },
                                            label = { Text(year.shortLabel) },
                                            modifier = Modifier.testTag("settings_year_${year.id}")
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Daily Study Target",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${prefs.dailyTargetHours} hrs/day",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = prefs.dailyTargetHours.toFloat(),
                                    onValueChange = { viewModel.updateDailyTarget(it.toInt()) },
                                    valueRange = 1f..12f,
                                    steps = 10
                                )

                                Text(
                                    text = "Default Answer Length",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ExamMarksOption.entries.forEach { option ->
                                        FilterChip(
                                            selected = prefs.defaultMarks == option,
                                            onClick = { viewModel.selectDefaultMarks(option) },
                                            label = { Text(option.label) },
                                            modifier = Modifier.testTag("settings_marks_${option.marks}")
                                        )
                                    }
                                }

                                Text(
                                    text = "Default Smart Notes Level",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ExplanationLevel.entries.forEach { level ->
                                        FilterChip(
                                            selected = prefs.preferredLevel == level,
                                            onClick = { viewModel.selectPreferredLevel(level) },
                                            label = {
                                                Text("${level.title} — ${level.subtitle}")
                                            },
                                            modifier = Modifier.testTag("settings_level_${level.level}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Theme Appearance
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Reading Theme",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Light theme is optimized for clinical textbook readability; Dark uses deep navy & medical teal.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ThemeMode.entries.forEach { mode ->
                                        val isSelected = prefs.themeMode == mode
                                        val icon = when (mode) {
                                            ThemeMode.LIGHT -> Icons.Filled.LightMode
                                            ThemeMode.DARK -> Icons.Filled.DarkMode
                                            ThemeMode.SYSTEM -> Icons.Filled.SettingsBrightness
                                        }
                                        val hint = when (mode) {
                                            ThemeMode.LIGHT -> "Default"
                                            ThemeMode.DARK -> "Night"
                                            ThemeMode.SYSTEM -> "Auto"
                                        }
                                        Surface(
                                            onClick = { viewModel.selectThemeMode(mode) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("settings_theme_${mode.name}"),
                                            shape = MaterialTheme.shapes.small,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLow
                                            },
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = mode.label,
                                                    tint = if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Text(
                                                    text = mode.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                Text(
                                                    text = hint,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Local Database & Safety Summary
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Security,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Offline Storage & Data Safety",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Text(
                                    text = "Room SQLite + Jetpack DataStore active offline. Non-destructive schema enabled (${data.totalSubjects} subjects, ${data.coverage.totalChapters} chapters, ${data.coverage.totalTopics} topics stored locally).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            exportBackupLauncher.launch("MED_SIGN_Backup_${System.currentTimeMillis() / 1000}.json")
                                        },
                                        modifier = Modifier.testTag("settings_export_backup_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Export Backup (.json)")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                        },
                                        modifier = Modifier.testTag("settings_restore_backup_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudUpload,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Restore Backup")
                                    }
                                }
                                Text(
                                    text = "Backup exports your cached Smart Exam Notes, Revision Book, personal notes, Flashcards, Study Plan, custom chapters/topics, and bookmarks without overwriting verified notes on restore.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        viewModel.reopenOnboarding()
                                        onReopenOnboarding()
                                    },
                                    modifier = Modifier.testTag("settings_reopen_onboarding_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RestartAlt,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.padding(4.dp))
                                    Text("Revisit Onboarding Wizard")
                                }
                            }
                        }
                    }

                    // About MED SIGN Card
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_about_med_sign_card"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                com.example.ui.components.MedSignBrandLockup(
                                    subtitle = "Official Medical Education Platform",
                                    logoSize = 46.dp
                                )
                                Text(
                                    text = "MED SIGN unifies MBBS structured syllabus notes, daily theory tests, formal examinations, AI post-test mistake analysis, exam-oriented notes & flashcards, and verified Parent / Guardian academic monitoring.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Product Identity",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "MED SIGN · Student / Parent / Admin",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Data & Cloud Continuity",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Firebase + Offline Room Preserved",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }

                    item {
                        com.example.ui.components.MedSignFooterBar()
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}
