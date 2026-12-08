package com.personalvault.app.feature.unlock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidOutlinedPillButton
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.platform.BiometricAuthenticator

/**
 * Native device-lock unlock screen (and one-time legacy password vault migration if present).
 */
@Composable
fun UnlockVaultScreen(
    viewModel: UnlockVaultViewModel,
    biometricAuthenticator: BiometricAuthenticator,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? FragmentActivity
    val glass = VaultTheme.glass

    val promptTitle = stringResource(R.string.unlock_device_prompt_title)
    val promptSubtitle = stringResource(R.string.unlock_device_prompt_subtitle)

    var autoPrompted by remember { mutableStateOf(false) }
    var legacyPasswordInput by remember { mutableStateOf("") }
    var showLegacyPassword by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            legacyPasswordInput = ""
        }
    }

    LaunchedEffect(uiState.isAppLockEnabled, uiState.isDeviceCredentialAvailable, uiState.isLegacyPasswordVault, activity) {
        if (!autoPrompted &&
            uiState.isAppLockEnabled &&
            !uiState.isLegacyPasswordVault &&
            uiState.isDeviceCredentialAvailable &&
            activity != null
        ) {
            autoPrompted = true
            biometricAuthenticator.authenticateDeviceCredential(
                activity = activity,
                title = promptTitle,
                subtitle = promptSubtitle,
                onSuccess = { viewModel.unlockWithDeviceCredentialSuccess() },
                onFailureOrCancel = { err ->
                    if (err != null) viewModel.reportAuthError(err)
                }
            )
        }
    }

    LiquidGlassScaffold(modifier = modifier) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                !uiState.isAppLockEnabled && !uiState.isLegacyPasswordVault -> {
                    CircularProgressIndicator(color = glass.accent)
                }

                uiState.isLegacyPasswordVault -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(glass.iconBadgeSurface)
                                .border(1.dp, glass.specularBorderTop.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = glass.textPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = stringResource(R.string.unlock_legacy_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = glass.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.unlock_legacy_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))

                        LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            LiquidTextField(
                                value = legacyPasswordInput,
                                onValueChange = {
                                    legacyPasswordInput = it
                                    viewModel.clearError()
                                },
                                label = stringResource(R.string.unlock_legacy_password_label),
                                visualTransformation = if (showLegacyPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showLegacyPassword = !showLegacyPassword }) {
                                        Icon(
                                            imageVector = if (showLegacyPassword) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (showLegacyPassword) {
                                                stringResource(R.string.common_hide_password)
                                            } else {
                                                stringResource(R.string.common_show_password)
                                            },
                                            tint = glass.textSecondary
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            uiState.errorMessage?.let { error ->
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = error,
                                    color = glass.coral,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                        if (uiState.isLoading) {
                            CircularProgressIndicator(color = glass.accent)
                        } else {
                            LiquidPillButton(
                                text = stringResource(R.string.unlock_legacy_migrate_button),
                                onClick = {
                                    val pw = legacyPasswordInput
                                    legacyPasswordInput = ""
                                    viewModel.migrateLegacyVault(pw)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LiquidOutlinedPillButton(
                                text = stringResource(R.string.unlock_legacy_reset_button),
                                contentColor = glass.coral,
                                onClick = { showResetConfirm = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(glass.iconBadgeSurface)
                                .border(1.dp, glass.specularBorderTop.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = glass.textPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = glass.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (uiState.isDeviceCredentialAvailable) {
                                stringResource(R.string.unlock_device_instructions)
                            } else {
                                stringResource(R.string.unlock_no_device_lock_notice)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        uiState.errorMessage?.let { error ->
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = error,
                                color = glass.coral,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                        if (uiState.isLoading) {
                            CircularProgressIndicator(color = glass.accent)
                        } else if (uiState.isDeviceCredentialAvailable && activity != null) {
                            LiquidPillButton(
                                text = stringResource(R.string.unlock_device_button),
                                icon = Icons.Outlined.Fingerprint,
                                onClick = {
                                    viewModel.clearError()
                                    biometricAuthenticator.authenticateDeviceCredential(
                                        activity = activity,
                                        title = promptTitle,
                                        subtitle = promptSubtitle,
                                        onSuccess = { viewModel.unlockWithDeviceCredentialSuccess() },
                                        onFailureOrCancel = { err ->
                                            if (err != null) viewModel.reportAuthError(err)
                                        }
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LiquidPillButton(
                                text = stringResource(R.string.unlock_open_direct_button),
                                onClick = { viewModel.unlockWithoutLockAndDisableAppLock() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = glass.glassSurfaceBottom,
            titleContentColor = glass.textPrimary,
            textContentColor = glass.textSecondary,
            shape = RoundedCornerShape(16.dp),
            title = { Text(stringResource(R.string.unlock_legacy_reset_dialog_title)) },
            text = { Text(stringResource(R.string.unlock_legacy_reset_dialog_message)) },
            confirmButton = {
                LiquidPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        showResetConfirm = false
                        legacyPasswordInput = ""
                        viewModel.resetLegacyVault()
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
                }
            }
        )
    }
}
