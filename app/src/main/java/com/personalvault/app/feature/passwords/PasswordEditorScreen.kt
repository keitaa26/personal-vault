package com.personalvault.app.feature.passwords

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidFilterChip
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidOutlinedPillButton
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar
import com.personalvault.app.domain.model.PasswordGeneratorConfig
import kotlin.math.roundToInt

@Composable
fun PasswordEditorScreen(
    viewModel: PasswordEditorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass

    var serviceName by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loginUrl by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var generatorLength by remember { mutableIntStateOf(PasswordGeneratorConfig.DEFAULT_LENGTH) }

    LaunchedEffect(uiState.seed) {
        val seed = uiState.seed ?: return@LaunchedEffect
        serviceName = seed.serviceName
        selectedCategoryId = seed.categoryId
        username = seed.username
        password = seed.password
        loginUrl = seed.loginUrl
        notes = seed.notes
        viewModel.consumeSeed()
    }

    DisposableEffect(Unit) {
        onDispose {
            serviceName = ""
            username = ""
            password = ""
            loginUrl = ""
            notes = ""
        }
    }

    LiquidGlassScaffold(
        modifier = modifier,
        topBar = {
            LiquidTopBar(
                title = if (uiState.isEditMode) {
                    stringResource(R.string.passwords_editor_edit_title)
                } else {
                    stringResource(R.string.passwords_editor_add_title)
                },
                onBack = onBack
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
                        value = serviceName,
                        onValueChange = {
                            serviceName = it
                            viewModel.clearError()
                        },
                        label = stringResource(R.string.passwords_editor_service_label),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (uiState.categories.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.common_category),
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
                        value = username,
                        onValueChange = { username = it },
                        label = stringResource(R.string.passwords_label_username),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    LiquidTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            viewModel.clearError()
                        },
                        label = stringResource(R.string.passwords_editor_password_label),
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
                    Text(
                        text = stringResource(R.string.passwords_generator_length_format, generatorLength),
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.textSecondary
                    )
                    Slider(
                        value = generatorLength.toFloat(),
                        onValueChange = { generatorLength = it.roundToInt() },
                        valueRange = 8f..32f,
                        steps = 23,
                        colors = SliderDefaults.colors(
                            thumbColor = glass.accent,
                            activeTrackColor = glass.accent
                        )
                    )
                    LiquidOutlinedPillButton(
                        text = stringResource(R.string.passwords_generator_button),
                        icon = Icons.Outlined.Casino,
                        onClick = {
                            viewModel.generatePassword(
                                PasswordGeneratorConfig(length = generatorLength)
                            )?.let { generated ->
                                password = generated
                                showPassword = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    LiquidTextField(
                        value = loginUrl,
                        onValueChange = {
                            loginUrl = it
                            viewModel.clearError()
                        },
                        label = stringResource(R.string.passwords_editor_url_label),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    LiquidTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = stringResource(R.string.passwords_editor_notes_label),
                        singleLine = false,
                        minLines = 3,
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
                        text = stringResource(R.string.common_save),
                        onClick = {
                            viewModel.save(
                                serviceName = serviceName,
                                categoryId = selectedCategoryId,
                                username = username,
                                password = password,
                                loginUrl = loginUrl,
                                notes = notes,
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
}
