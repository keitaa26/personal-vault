package com.personalvault.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidFilterChip
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidTopBar
import com.personalvault.app.core.platform.BiometricAuthenticator
import com.personalvault.app.domain.model.AppThemeMode

@Composable
fun SecuritySettingsScreen(
    viewModel: SecuritySettingsViewModel,
    biometricAuthenticator: BiometricAuthenticator,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass
    val snackbarHostState = androidx.compose.runtime.remember { SnackbarHostState() }
    val activity = LocalContext.current as? FragmentActivity

    val enablePromptTitle = stringResource(R.string.settings_applock_enable_prompt_title)
    val enablePromptSubtitle = stringResource(R.string.settings_applock_enable_prompt_subtitle)
    val disablePromptTitle = stringResource(R.string.settings_applock_disable_prompt_title)
    val disablePromptSubtitle = stringResource(R.string.settings_applock_disable_prompt_subtitle)
    val unavailableError = stringResource(R.string.settings_applock_unavailable_error)

    LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
        val message = uiState.statusMessage ?: uiState.errorMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessages()
        }
    }

    LiquidGlassScaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LiquidTopBar(title = stringResource(R.string.settings_title), onBack = onBack)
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
            LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_applock_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                !uiState.isDeviceCredentialAvailable ->
                                    stringResource(R.string.settings_applock_unavailable_desc)
                                uiState.preferences.appLockEnabled ->
                                    stringResource(R.string.settings_applock_on_desc)
                                else ->
                                    stringResource(R.string.settings_applock_off_desc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                    Switch(
                        checked = uiState.preferences.appLockEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                if (uiState.isDeviceCredentialAvailable && activity != null) {
                                    biometricAuthenticator.authenticateDeviceCredential(
                                        activity = activity,
                                        title = enablePromptTitle,
                                        subtitle = enablePromptSubtitle,
                                        onSuccess = { viewModel.setAppLockEnabled(true) },
                                        onFailureOrCancel = { err ->
                                            if (err != null) viewModel.reportError(err)
                                        }
                                    )
                                } else {
                                    viewModel.reportError(unavailableError)
                                }
                            } else {
                                if (uiState.isDeviceCredentialAvailable && activity != null) {
                                    biometricAuthenticator.authenticateDeviceCredential(
                                        activity = activity,
                                        title = disablePromptTitle,
                                        subtitle = disablePromptSubtitle,
                                        onSuccess = { viewModel.setAppLockEnabled(false) },
                                        onFailureOrCancel = { err ->
                                            if (err != null) viewModel.reportError(err)
                                        }
                                    )
                                } else {
                                    viewModel.setAppLockEnabled(false)
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = glass.accent)
                    )
                }
            }

            LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.settings_theme_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        LiquidFilterChip(
                            selected = uiState.preferences.themeMode == mode,
                            label = when (mode) {
                                AppThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                                AppThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                            },
                            onClick = { viewModel.setThemeMode(mode) }
                        )
                    }
                }
            }

            LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                if (uiState.preferences.appLockEnabled) {
                    Text(
                        stringResource(R.string.settings_autolock_inactivity_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            60L to R.string.settings_duration_1m,
                            120L to R.string.settings_duration_2m,
                            300L to R.string.settings_duration_5m
                        ).forEach { (sec, labelRes) ->
                            LiquidFilterChip(
                                selected = uiState.preferences.autoLockTimeoutSeconds == sec,
                                label = stringResource(labelRes),
                                onClick = { viewModel.setAutoLockTimeoutSeconds(sec) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.settings_autolock_background_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0L to R.string.settings_duration_immediately,
                            30L to R.string.settings_duration_30s,
                            60L to R.string.settings_duration_1m
                        ).forEach { (sec, labelRes) ->
                            LiquidFilterChip(
                                selected = uiState.preferences.backgroundLockTimeoutSeconds == sec,
                                label = stringResource(labelRes),
                                onClick = { viewModel.setBackgroundLockTimeoutSeconds(sec) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                Text(
                    stringResource(R.string.settings_clipboard_clear_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        15L to R.string.settings_duration_15s,
                        30L to R.string.settings_duration_30s,
                        60L to R.string.settings_duration_60s
                    ).forEach { (sec, labelRes) ->
                        LiquidFilterChip(
                            selected = uiState.preferences.clipboardClearTimeoutSeconds == sec,
                            label = stringResource(labelRes),
                            onClick = { viewModel.setClipboardClearTimeoutSeconds(sec) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_protect_recents_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = glass.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_protect_recents_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary
                        )
                    }
                    Switch(
                        checked = uiState.preferences.protectRecentApps,
                        onCheckedChange = { viewModel.setProtectRecentApps(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = glass.accent)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
