package com.personalvault.app.feature.links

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidFilterChip
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassIconButton
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidOutlinedPillButton
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidStatusPill
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.TutorialLink
import com.personalvault.app.domain.model.TutorialSourceType

@Composable
fun TutorialLinksScreen(
    viewModel: TutorialLinksViewModel,
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass
    val snackbarHostState = remember { SnackbarHostState() }
    val categoryNames = uiState.categories.associate { it.id to it.name }

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingLink by remember { mutableStateOf<TutorialLink?>(null) }
    var deletingLink by remember { mutableStateOf<TutorialLink?>(null) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    LiquidGlassScaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LiquidTopBar(
                title = stringResource(R.string.links_title),
                onBack = onBack,
                actions = {
                    LiquidGlassIconButton(
                        icon = Icons.Outlined.Category,
                        contentDescription = stringResource(R.string.links_cd_categories),
                        onClick = onOpenCategories
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingLink = null
                    viewModel.clearMessages()
                    showEditorDialog = true
                },
                shape = CircleShape,
                containerColor = glass.accent,
                contentColor = Color.White
            ) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.links_cd_add))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.links_offline_notice),
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            LiquidTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.onSearchQueryChanged(it) },
                label = stringResource(R.string.links_search_label),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = glass.textSecondary) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.common_clear),
                                tint = glass.textSecondary
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidFilterChip(
                    selected = uiState.selectedSourceType == null,
                    label = stringResource(R.string.links_filter_all_sources),
                    onClick = { viewModel.onSourceSelected(null) }
                )
                TutorialSourceType.entries.forEach { source ->
                    LiquidFilterChip(
                        selected = uiState.selectedSourceType == source,
                        label = source.displayLabel,
                        onClick = { viewModel.onSourceSelected(source) }
                    )
                }
            }

            if (uiState.categories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidFilterChip(
                        selected = uiState.selectedCategoryId == null,
                        label = stringResource(R.string.common_all_categories),
                        onClick = { viewModel.onCategorySelected(null) }
                    )
                    uiState.categories.forEach { category ->
                        LiquidFilterChip(
                            selected = uiState.selectedCategoryId == category.id,
                            label = category.name,
                            onClick = { viewModel.onCategorySelected(category.id) }
                        )
                    }
                }
            }

            uiState.errorMessage?.let { error ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = error,
                    color = glass.coral,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = glass.accent)
                    }
                }
                uiState.links.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (uiState.searchQuery.isBlank() &&
                                    uiState.selectedCategoryId == null &&
                                    uiState.selectedSourceType == null
                                ) {
                                    stringResource(R.string.links_empty_initial)
                                } else {
                                    stringResource(R.string.links_empty_filtered)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = glass.textSecondary
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.links, key = { it.id }) { link ->
                            TutorialLinkCard(
                                link = link,
                                categoryName = link.categoryId?.let { categoryNames[it] },
                                onOpenUrl = { viewModel.openExternalUrl(link.url) },
                                onEdit = {
                                    editingLink = link
                                    viewModel.clearMessages()
                                    showEditorDialog = true
                                },
                                onDelete = { deletingLink = link }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        TutorialLinkEditorDialog(
            initial = editingLink,
            categories = uiState.categories,
            isSaving = uiState.isSaving,
            errorMessage = uiState.errorMessage,
            onDismiss = {
                showEditorDialog = false
                editingLink = null
                viewModel.clearMessages()
            },
            onSave = { categoryId, title, url, source, desc, notes, tags ->
                viewModel.saveLink(
                    linkId = editingLink?.id,
                    categoryId = categoryId,
                    title = title,
                    url = url,
                    sourceType = source,
                    description = desc,
                    notes = notes,
                    tagsCommaSeparated = tags,
                    onSaved = {
                        showEditorDialog = false
                        editingLink = null
                    }
                )
            }
        )
    }

    deletingLink?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingLink = null },
            containerColor = glass.glassSurfaceBottom,
            titleContentColor = glass.textPrimary,
            textContentColor = glass.textSecondary,
            shape = RoundedCornerShape(16.dp),
            title = { Text(stringResource(R.string.links_delete_title)) },
            text = { Text(stringResource(R.string.links_delete_message, target.title)) },
            confirmButton = {
                LiquidPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        deletingLink = null
                        viewModel.deleteLink(target.id)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingLink = null }) {
                    Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun TutorialLinkCard(
    link: TutorialLink,
    categoryName: String?,
    onOpenUrl: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = VaultTheme.glass
    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidStatusPill(text = link.sourceType.displayLabel, color = glass.accent)
                    if (categoryName != null) {
                        LiquidStatusPill(text = categoryName, color = glass.textSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = link.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidGlassIconButton(
                    icon = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.common_edit),
                    onClick = onEdit
                )
                LiquidGlassIconButton(
                    icon = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.common_delete),
                    tint = glass.coral,
                    onClick = onDelete
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = link.url, style = MaterialTheme.typography.bodySmall, color = glass.textMuted)
        link.description?.let { desc ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = desc, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
        }
        link.notes?.let { notes ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.common_notes_prefix, notes),
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary
            )
        }
        if (link.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = link.tags.joinToString("  ") { "#$it" },
                style = MaterialTheme.typography.labelSmall,
                color = glass.accent
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LiquidOutlinedPillButton(
            text = stringResource(R.string.links_open_button),
            icon = Icons.AutoMirrored.Outlined.OpenInNew,
            onClick = onOpenUrl
        )
    }
}

@Composable
private fun TutorialLinkEditorDialog(
    initial: TutorialLink?,
    categories: List<Category>,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, TutorialSourceType?, String?, String?, String) -> Unit
) {
    val glass = VaultTheme.glass
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }
    var selectedCategoryId by remember(initial) { mutableStateOf(initial?.categoryId) }
    var selectedSource by remember(initial) { mutableStateOf(initial?.sourceType) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }
    var tags by remember(initial) { mutableStateOf(initial?.tags?.joinToString(", ").orEmpty()) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = glass.glassSurfaceBottom,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                if (initial == null) {
                    stringResource(R.string.links_editor_add_title)
                } else {
                    stringResource(R.string.links_editor_edit_title)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.links_editor_title_label),
                    modifier = Modifier.fillMaxWidth()
                )
                LiquidTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = stringResource(R.string.links_editor_url_label),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.links_editor_platform_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TutorialSourceType.entries.forEach { source ->
                        LiquidFilterChip(
                            selected = selectedSource == source,
                            label = source.displayLabel,
                            onClick = {
                                selectedSource = if (selectedSource == source) null else source
                            }
                        )
                    }
                }
                if (categories.isNotEmpty()) {
                    Text(
                        stringResource(R.string.common_category),
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.textSecondary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiquidFilterChip(
                            selected = selectedCategoryId == null,
                            label = stringResource(R.string.common_uncategorized),
                            onClick = { selectedCategoryId = null }
                        )
                        categories.forEach { cat ->
                            LiquidFilterChip(
                                selected = selectedCategoryId == cat.id,
                                label = cat.name,
                                onClick = { selectedCategoryId = cat.id }
                            )
                        }
                    }
                }
                LiquidTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = stringResource(R.string.common_tags_label),
                    modifier = Modifier.fillMaxWidth()
                )
                LiquidTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = stringResource(R.string.links_editor_description_label),
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                LiquidTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = stringResource(R.string.links_editor_notes_label),
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = glass.coral,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            LiquidPillButton(
                text = stringResource(R.string.common_save),
                enabled = !isSaving,
                onClick = {
                    onSave(selectedCategoryId, title, url, selectedSource, description, notes, tags)
                }
            )
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
            }
        }
    )
}
