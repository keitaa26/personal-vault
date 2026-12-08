package com.personalvault.app.feature.notes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidFilterChip
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassIconButton
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar

@Composable
fun PrivateNoteEditorScreen(
    viewModel: PrivateNoteEditorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass

    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.seedNote) {
        val seed = uiState.seedNote ?: return@LaunchedEffect
        title = seed.title
        body = seed.body
        tags = seed.tags.joinToString(", ")
        selectedCategoryId = seed.categoryId
        viewModel.consumeSeed()
    }

    DisposableEffect(Unit) {
        onDispose {
            title = ""
            body = ""
            tags = ""
        }
    }

    LiquidGlassScaffold(
        modifier = modifier,
        topBar = {
            LiquidTopBar(
                title = if (uiState.isEditMode) {
                    stringResource(R.string.notes_editor_edit_title)
                } else {
                    stringResource(R.string.notes_editor_add_title)
                },
                onBack = onBack,
                actions = {
                    if (uiState.isEditMode) {
                        LiquidGlassIconButton(
                            icon = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.notes_cd_delete),
                            tint = glass.coral,
                            onClick = { showDeleteConfirm = true }
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = glass.accent)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    LiquidTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            viewModel.clearError()
                        },
                        label = stringResource(R.string.notes_editor_title_label),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (uiState.categories.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.common_category),
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LiquidFilterChip(
                                selected = selectedCategoryId == null,
                                label = stringResource(R.string.common_uncategorized),
                                onClick = { selectedCategoryId = null }
                            )
                            uiState.categories.forEach { category ->
                                LiquidFilterChip(
                                    selected = selectedCategoryId == category.id,
                                    label = category.name,
                                    onClick = { selectedCategoryId = category.id }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LiquidTextField(
                        value = tags,
                        onValueChange = { tags = it },
                        label = stringResource(R.string.common_tags_label),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    LiquidTextField(
                        value = body,
                        onValueChange = {
                            body = it
                            viewModel.clearError()
                        },
                        label = stringResource(R.string.notes_editor_body_label),
                        singleLine = false,
                        minLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )

                    uiState.errorMessage?.let { error ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = error,
                            color = glass.coral,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                if (uiState.isSaving) {
                    CircularProgressIndicator(
                        color = glass.accent,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                } else {
                    LiquidPillButton(
                        text = stringResource(R.string.notes_save_button),
                        onClick = {
                            viewModel.save(
                                categoryId = selectedCategoryId,
                                title = title,
                                body = body,
                                tagsCommaSeparated = tags,
                                onSaved = onBack
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = glass.glassSurfaceBottom,
            titleContentColor = glass.textPrimary,
            textContentColor = glass.textSecondary,
            shape = RoundedCornerShape(16.dp),
            title = { Text(stringResource(R.string.notes_delete_title)) },
            text = { Text(stringResource(R.string.notes_delete_message)) },
            confirmButton = {
                LiquidPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteNote(onDeleted = onBack)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
                }
            }
        )
    }
}
