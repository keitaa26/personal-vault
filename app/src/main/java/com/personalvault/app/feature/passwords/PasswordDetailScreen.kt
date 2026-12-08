package com.personalvault.app.feature.passwords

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
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassHeroCard
import com.personalvault.app.core.designsystem.LiquidGlassIconButton
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidOutlinedPillButton
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidStatusPill
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar

@Composable
fun PasswordDetailScreen(
    viewModel: PasswordDetailViewModel,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.hidePassword()
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusMessage()
        }
    }

    LiquidGlassScaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LiquidTopBar(
                title = uiState.summary?.serviceName ?: stringResource(R.string.passwords_detail_default_title),
                onBack = onBack,
                actions = {
                    uiState.summary?.let { summary ->
                        LiquidGlassIconButton(
                            icon = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.common_edit),
                            onClick = { onEdit(summary.id) }
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.common_delete),
                            tint = glass.coral,
                            onClick = { showDeleteConfirm = true }
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = glass.accent)
                }
            }
            uiState.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        color = glass.coral,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            else -> {
                val summary = uiState.summary ?: return@LiquidGlassScaffold
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LiquidGlassHeroCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.passwords_detail_encrypted_header),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary
                            )
                            uiState.categoryName?.let { cat ->
                                LiquidStatusPill(text = cat, color = glass.accent)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.revealedPassword ?: "••••••••••••",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = glass.textPrimary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LiquidOutlinedPillButton(
                                text = if (uiState.revealedPassword != null) {
                                    stringResource(R.string.passwords_action_hide)
                                } else {
                                    stringResource(R.string.passwords_action_show)
                                },
                                icon = if (uiState.revealedPassword != null) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                onClick = { viewModel.requestRevealPassword() },
                                modifier = Modifier.weight(1f)
                            )
                            LiquidPillButton(
                                text = stringResource(R.string.passwords_action_copy),
                                icon = Icons.Outlined.ContentCopy,
                                onClick = { viewModel.requestCopyPassword() },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.passwords_label_service),
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textMuted
                        )
                        Text(
                            text = summary.serviceName,
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )

                        summary.username?.let { username ->
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = glass.specularBorderTop.copy(alpha = 0.14f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.passwords_label_username),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.textMuted
                                    )
                                    Text(
                                        text = username,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = glass.textPrimary
                                    )
                                }
                                LiquidGlassIconButton(
                                    icon = Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.passwords_cd_copy_username),
                                    onClick = { viewModel.copyUsername(username) }
                                )
                            }
                        }

                        summary.loginUrl?.let { url ->
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = glass.specularBorderTop.copy(alpha = 0.14f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.passwords_label_login_url),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textMuted
                            )
                            Text(
                                text = url,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }

                        uiState.notes?.let { notes ->
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = glass.specularBorderTop.copy(alpha = 0.14f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.passwords_label_encrypted_notes),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textMuted
                            )
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textPrimary
                            )
                        }
                    }
                }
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
            title = { Text(stringResource(R.string.passwords_delete_title)) },
            text = { Text(stringResource(R.string.passwords_delete_message)) },
            confirmButton = {
                LiquidPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteEntry(onDeleted = onBack)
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
