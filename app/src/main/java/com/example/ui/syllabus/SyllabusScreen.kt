package com.example.ui.syllabus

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SubjectCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyllabusScreen(
    viewModel: SyllabusViewModel,
    onOpenSubject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialogState by viewModel.dialogState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::openAddSubjectDialog,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("syllabus_add_subject_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(id = R.string.add_subject)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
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
                    val selectedYear = data.years.firstOrNull { it.id == data.selectedYearId }

                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 16.dp,
                            bottom = 88.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "MBBS Syllabus Browser",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = selectedYear?.description
                                        ?: "Browse academic years, subjects, chapters, and topics.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                data.years.forEach { year ->
                                    FilterChip(
                                        selected = year.id == data.selectedYearId,
                                        onClick = { viewModel.selectYear(year.id) },
                                        label = {
                                            Text(
                                                if (year.isTmPrioritized) {
                                                    "${year.shortLabel} ★"
                                                } else {
                                                    year.shortLabel
                                                }
                                            )
                                        },
                                        modifier = Modifier.testTag("syllabus_year_chip_${year.id}")
                                    )
                                }
                            }
                        }

                        item {
                            OutlinedTextField(
                                value = data.searchQuery,
                                onValueChange = viewModel::onSearchQueryChanged,
                                placeholder = { Text("Search subjects or short codes...") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null
                                    )
                                },
                                trailingIcon = {
                                    if (data.searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.onSearchQueryChanged("") }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Clear,
                                                contentDescription = "Clear search"
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("syllabus_search_input")
                            )
                        }

                        if (data.subjects.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = if (data.searchQuery.isNotBlank()) {
                                        "No Matching Subjects"
                                    } else {
                                        "No Subjects in This Year"
                                    },
                                    message = if (data.searchQuery.isNotBlank()) {
                                        "No subjects matched \"${data.searchQuery}\". Try another keyword or add a custom subject."
                                    } else {
                                        "Tap Add Custom Subject to configure subjects for this academic year."
                                    },
                                    actionLabel = if (data.searchQuery.isNotBlank()) {
                                        "Clear Search"
                                    } else {
                                        "Add Custom Subject"
                                    },
                                    onAction = {
                                        if (data.searchQuery.isNotBlank()) {
                                            viewModel.onSearchQueryChanged("")
                                        } else {
                                            viewModel.openAddSubjectDialog()
                                        }
                                    }
                                )
                            }
                        } else {
                            items(data.subjects, key = { it.id }) { subject ->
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

    if (dialogState.isOpen) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAddSubjectDialog,
            title = { Text(stringResource(id = R.string.add_subject)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = dialogState.name,
                        onValueChange = viewModel::onSubjectNameChanged,
                        label = { Text("Subject Name") },
                        placeholder = { Text("e.g. Orthopaedics") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_subject_name_input")
                    )
                    OutlinedTextField(
                        value = dialogState.shortCode,
                        onValueChange = viewModel::onSubjectCodeChanged,
                        label = { Text("Short Code (max 6 chars)") },
                        placeholder = { Text("e.g. ORTHO") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_subject_code_input")
                    )
                    OutlinedTextField(
                        value = dialogState.description,
                        onValueChange = viewModel::onSubjectDescriptionChanged,
                        label = { Text("Syllabus Focus (Optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = dialogState.isTmSupported,
                            onCheckedChange = viewModel::onSubjectTmToggled
                        )
                        Text(
                            text = "Prioritize for TM Question Bank",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    dialogState.errorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::saveCustomSubject,
                    enabled = !dialogState.isSaving,
                    modifier = Modifier.testTag("dialog_subject_save_button")
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAddSubjectDialog) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }
}
