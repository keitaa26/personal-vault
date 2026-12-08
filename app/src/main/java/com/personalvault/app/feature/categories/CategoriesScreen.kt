package com.personalvault.app.feature.categories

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassIconButton
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidStatusPill
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.VaultModuleType

@Composable
fun CategoriesScreen(
    viewModel: CategoriesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    val title = when (uiState.moduleType) {
        VaultModuleType.PASSWORD -> stringResource(R.string.categories_title_password)
        VaultModuleType.TUTORIAL -> stringResource(R.string.categories_title_tutorial)
        VaultModuleType.FINANCE -> stringResource(R.string.categories_title_finance)
        VaultModuleType.NOTE -> stringResource(R.string.categories_title_note)
        VaultModuleType.DOCUMENT -> stringResource(R.string.categories_title_document)
    }

    LiquidGlassScaffold(
        modifier = modifier,
        topBar = {
            LiquidTopBar(title = title, onBack = onBack)
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                shape = CircleShape,
                containerColor = glass.accent,
                contentColor = Color.White
            ) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.categories_cd_add))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = glass.coral,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = glass.accent)
                    }
                }
                uiState.categories.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.categories_empty),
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
                        items(uiState.categories, key = { it.id }) { category ->
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = category.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = glass.textPrimary
                                        )
                                        if (category.isSystem) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            LiquidStatusPill(
                                                text = stringResource(R.string.categories_system_badge),
                                                color = glass.accent
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LiquidGlassIconButton(
                                            icon = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.categories_cd_rename),
                                            onClick = { editingCategory = category }
                                        )
                                        LiquidGlassIconButton(
                                            icon = Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.categories_cd_delete),
                                            tint = glass.coral,
                                            onClick = { viewModel.requestDelete(category) }
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CategoryNameDialog(
            title = stringResource(R.string.categories_dialog_add_title),
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                showCreateDialog = false
                viewModel.createCategory(name)
            }
        )
    }

    editingCategory?.let { category ->
        CategoryNameDialog(
            title = stringResource(R.string.categories_dialog_rename_title),
            initialName = category.name,
            onDismiss = { editingCategory = null },
            onConfirm = { newName ->
                editingCategory = null
                viewModel.renameCategory(category.id, newName)
            }
        )
    }

    uiState.deletePrompt?.let { prompt ->
        val replacementOptions = uiState.categories.filter { it.id != prompt.category.id }
        DeleteCategoryDialog(
            prompt = prompt,
            replacementOptions = replacementOptions,
            onDismiss = { viewModel.dismissDeletePrompt() },
            onConfirm = { replacementId -> viewModel.confirmDelete(replacementId) }
        )
    }
}

@Composable
private fun CategoryNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val glass = VaultTheme.glass
    var nameInput by remember { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.glassSurfaceBottom,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        shape = RoundedCornerShape(16.dp),
        title = { Text(title) },
        text = {
            LiquidTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = stringResource(R.string.categories_field_name_label),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            LiquidPillButton(
                text = stringResource(R.string.common_save),
                enabled = nameInput.isNotBlank(),
                onClick = { onConfirm(nameInput) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
            }
        }
    )
}

@Composable
private fun DeleteCategoryDialog(
    prompt: DeleteCategoryPrompt,
    replacementOptions: List<Category>,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit
) {
    val glass = VaultTheme.glass
    var selectedReplacementId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.glassSurfaceBottom,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        shape = RoundedCornerShape(16.dp),
        title = { Text(stringResource(R.string.categories_delete_title, prompt.category.name)) },
        text = {
            Column {
                if (prompt.usageCount > 0) {
                    Text(
                        text = stringResource(R.string.categories_delete_in_use_message, prompt.usageCount),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedReplacementId == null,
                            onClick = { selectedReplacementId = null },
                            colors = RadioButtonDefaults.colors(selectedColor = glass.accent)
                        )
                        Text(stringResource(R.string.common_uncategorized_lower), color = glass.textPrimary)
                    }
                    replacementOptions.forEach { option ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedReplacementId == option.id,
                                onClick = { selectedReplacementId = option.id },
                                colors = RadioButtonDefaults.colors(selectedColor = glass.accent)
                            )
                            Text(option.name, color = glass.textPrimary)
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.categories_delete_empty_message),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            LiquidPillButton(
                text = stringResource(R.string.common_delete),
                onClick = { onConfirm(selectedReplacementId) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
            }
        }
    )
}
