package com.personalvault.app.feature.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.backup.StagedRestorePreview
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassHeroCard
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidOutlinedPillButton
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidStatusPill
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar

@Composable
fun BackupRestoreScreen(
    viewModel: BackupRestoreViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass
    val context = LocalContext.current

    var showCreateBackupDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) {
            viewModel.clearPendingBackupPasswords()
            return@rememberLauncherForActivityResult
        }
        val stream = context.contentResolver.openOutputStream(uri)
        if (stream != null) {
            viewModel.executeBackupToStream(stream)
        } else {
            viewModel.clearPendingBackupPasswords()
        }
    }

    val openRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingRestoreUri = uri
    }

    LiquidGlassScaffold(
        modifier = modifier,
        topBar = {
            LiquidTopBar(
                title = if (uiState.restoreOnlyMode) {
                    stringResource(R.string.backup_restore_only_title)
                } else {
                    stringResource(R.string.backup_title)
                },
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!uiState.restoreOnlyMode) {
                LiquidGlassHeroCard(modifier = Modifier.fillMaxWidth()) {
                    LiquidStatusPill(text = stringResource(R.string.backup_format_badge), color = glass.accent)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.backup_create_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.backup_create_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    LiquidPillButton(
                        text = stringResource(R.string.backup_create_button),
                        enabled = !uiState.isBusy,
                        onClick = {
                            viewModel.clearMessages()
                            showCreateBackupDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.backup_restore_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.backup_restore_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                LiquidOutlinedPillButton(
                    text = stringResource(R.string.backup_pick_file_button),
                    enabled = !uiState.isBusy,
                    onClick = {
                        viewModel.clearMessages()
                        openRestoreLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            uiState.stagedPreview?.let { preview ->
                StagedRestorePreviewCard(
                    preview = preview,
                    isBusy = uiState.isBusy,
                    onConfirm = { viewModel.confirmStagedRestore() },
                    onDiscard = { viewModel.discardStagedRestore() }
                )
            }

            if (uiState.isBusy) {
                CircularProgressIndicator(
                    color = glass.accent,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            uiState.statusMessage?.let { status ->
                Text(
                    text = status,
                    color = glass.emerald,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = glass.coral,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }

    if (showCreateBackupDialog) {
        CreateBackupPasswordDialog(
            onDismiss = { showCreateBackupDialog = false },
            onConfirm = { password, confirm ->
                if (viewModel.prepareBackupPassword(password, confirm)) {
                    showCreateBackupDialog = false
                    createBackupLauncher.launch("personal-vault-backup.pvbk")
                } else {
                    showCreateBackupDialog = false
                }
            }
        )
    }

    pendingRestoreUri?.let { uri ->
        RestorePasswordDialog(
            onDismiss = { pendingRestoreUri = null },
            onConfirm = { password ->
                pendingRestoreUri = null
                val stream = context.contentResolver.openInputStream(uri)
                if (stream != null) {
                    viewModel.stageRestoreFromStream(stream, password)
                }
            }
        )
    }
}

@Composable
private fun StagedRestorePreviewCard(
    preview: StagedRestorePreview,
    isBusy: Boolean,
    onConfirm: () -> Unit,
    onDiscard: () -> Unit
) {
    val glass = VaultTheme.glass
    LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.backup_preview_title),
            style = MaterialTheme.typography.titleMedium,
            color = glass.textPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            stringResource(R.string.backup_preview_format_version, preview.summary.formatVersion),
            color = glass.textSecondary
        )
        Text(
            stringResource(R.string.backup_preview_schema_version, preview.summary.schemaVersion),
            color = glass.textSecondary
        )
        Text(
            stringResource(R.string.backup_preview_file_count, preview.summary.fileCount),
            color = glass.textSecondary
        )
        Text(
            stringResource(R.string.backup_preview_document_count, preview.summary.documentCount),
            color = glass.textSecondary
        )
        if (preview.willOverwriteActiveVault) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.backup_preview_overwrite_warning),
                color = glass.coral,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        LiquidPillButton(
            text = stringResource(R.string.backup_preview_confirm_button),
            enabled = !isBusy,
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        LiquidOutlinedPillButton(
            text = stringResource(R.string.backup_preview_discard_button),
            enabled = !isBusy,
            onClick = onDiscard,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CreateBackupPasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val glass = VaultTheme.glass
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            password = ""
            confirm = ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.glassSurfaceBottom,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        shape = RoundedCornerShape(16.dp),
        title = { Text(stringResource(R.string.backup_dialog_create_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.backup_password_label),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                LiquidTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = stringResource(R.string.backup_confirm_password_label),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            LiquidPillButton(
                text = stringResource(R.string.backup_choose_location_button),
                onClick = {
                    val p = password
                    val c = confirm
                    password = ""
                    confirm = ""
                    onConfirm(p, c)
                }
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
private fun RestorePasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val glass = VaultTheme.glass
    var password by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { password = "" }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.glassSurfaceBottom,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        shape = RoundedCornerShape(16.dp),
        title = { Text(stringResource(R.string.backup_dialog_restore_title)) },
        text = {
            LiquidTextField(
                value = password,
                onValueChange = { password = it },
                label = stringResource(R.string.backup_password_label),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            LiquidPillButton(
                text = stringResource(R.string.common_verify),
                enabled = password.isNotEmpty(),
                onClick = {
                    val p = password
                    password = ""
                    onConfirm(p)
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
            }
        }
    )
}
