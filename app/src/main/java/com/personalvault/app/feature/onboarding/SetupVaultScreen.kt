package com.personalvault.app.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassHeroCard
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidOutlinedPillButton
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidStatusPill
import com.personalvault.app.core.designsystem.LiquidTextField

/**
 * First-time vault initialization screen (UC-01 / FL-02) with iOS Liquid Glass styling.
 */
@Composable
fun SetupVaultScreen(
    viewModel: SetupVaultViewModel,
    onRestoreFromBackup: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass

    var passwordInput by remember { mutableStateOf("") }
    var confirmInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var generatedRecoveryKey by remember { mutableStateOf<String?>(null) }
    var recoveryConfirmInput by remember { mutableStateOf("") }
    var acknowledgedOfflineRisk by remember { mutableStateOf(false) }
    val currentStep = if (generatedRecoveryKey == null) {
        SetupStep.CREATE_PASSWORD
    } else {
        SetupStep.CONFIRM_RECOVERY_KEY
    }

    fun clearTransientSecrets() {
        passwordInput = ""
        confirmInput = ""
        generatedRecoveryKey = null
        recoveryConfirmInput = ""
        acknowledgedOfflineRisk = false
    }

    DisposableEffect(Unit) {
        onDispose {
            clearTransientSecrets()
        }
    }

    LiquidGlassScaffold(modifier = modifier) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(glass.iconBadgeSurface)
                        .border(1.dp, glass.specularBorderTop.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (currentStep == SetupStep.CREATE_PASSWORD) {
                            Icons.Outlined.Lock
                        } else {
                            Icons.Outlined.Key
                        },
                        contentDescription = null,
                        tint = glass.textPrimary
                    )
                }
                LiquidStatusPill(
                    text = if (currentStep == SetupStep.CREATE_PASSWORD) {
                        stringResource(R.string.setup_step_1_badge)
                    } else {
                        stringResource(R.string.setup_step_2_badge)
                    },
                    color = glass.accent
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.setup_title),
                style = MaterialTheme.typography.displaySmall,
                color = glass.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))

            when (currentStep) {
                SetupStep.CREATE_PASSWORD -> {
                    Text(
                        text = stringResource(R.string.setup_subtitle_password),
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                    Spacer(modifier = Modifier.height(24.dp))

                    LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        LiquidTextField(
                            value = passwordInput,
                            onValueChange = {
                                passwordInput = it
                                viewModel.clearError()
                            },
                            label = stringResource(R.string.setup_master_password_label),
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = if (showPassword) {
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
                        Spacer(modifier = Modifier.height(12.dp))
                        LiquidTextField(
                            value = confirmInput,
                            onValueChange = {
                                confirmInput = it
                                viewModel.clearError()
                            },
                            label = stringResource(R.string.setup_confirm_master_password_label),
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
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
                    LiquidPillButton(
                        text = stringResource(R.string.setup_continue_recovery_key),
                        onClick = {
                            val key = viewModel.prepareRecoveryKey(passwordInput, confirmInput)
                            if (key != null) {
                                generatedRecoveryKey = key
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LiquidOutlinedPillButton(
                        text = stringResource(R.string.setup_restore_from_backup),
                        onClick = {
                            clearTransientSecrets()
                            viewModel.clearError()
                            onRestoreFromBackup()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                SetupStep.CONFIRM_RECOVERY_KEY -> {
                    Text(
                        text = stringResource(R.string.setup_subtitle_recovery),
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    LiquidGlassHeroCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.setup_recovery_key_header),
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = generatedRecoveryKey.orEmpty(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = glass.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        LiquidTextField(
                            value = recoveryConfirmInput,
                            onValueChange = {
                                recoveryConfirmInput = it
                                viewModel.clearError()
                            },
                            label = stringResource(R.string.setup_recovery_confirm_label),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = acknowledgedOfflineRisk,
                                onCheckedChange = { acknowledgedOfflineRisk = it },
                                colors = CheckboxDefaults.colors(checkedColor = glass.accent)
                            )
                            Text(
                                text = stringResource(R.string.setup_acknowledge_offline_risk),
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary
                            )
                        }

                        uiState.errorMessage?.let { error ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = error,
                                color = glass.coral,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    if (uiState.isLoading) {
                        CircularProgressIndicator(
                            color = glass.accent,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    } else {
                        LiquidPillButton(
                            text = stringResource(R.string.setup_initialize_vault),
                            enabled = acknowledgedOfflineRisk && recoveryConfirmInput.isNotBlank(),
                            onClick = {
                                val expectedKey = generatedRecoveryKey.orEmpty()
                                viewModel.completeSetup(
                                    masterPassword = passwordInput,
                                    confirmPassword = confirmInput,
                                    expectedRecoveryKey = expectedKey,
                                    enteredRecoveryKey = recoveryConfirmInput,
                                    onSuccess = { clearTransientSecrets() }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LiquidOutlinedPillButton(
                            text = stringResource(R.string.common_back),
                            onClick = {
                                clearTransientSecrets()
                                viewModel.clearError()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
