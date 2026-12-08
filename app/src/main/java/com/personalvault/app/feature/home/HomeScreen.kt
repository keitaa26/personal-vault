package com.personalvault.app.feature.home

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidBottomDock
import com.personalvault.app.core.designsystem.LiquidCrystalModuleCard
import com.personalvault.app.core.designsystem.LiquidDockItem
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassIconButton
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidSectionRow

/**
 * Clean, high-contrast offline dashboard built with strict anti-slop spacing,
 * single sapphire accent, neutral grouped surfaces, and zero duplicated navigation.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenPasswordVault: () -> Unit,
    onOpenPasswordEntry: (String) -> Unit,
    onQuickAddPassword: () -> Unit,
    onOpenTutorialLinks: () -> Unit,
    onOpenFinanceTracker: () -> Unit,
    onOpenPrivateNotes: () -> Unit,
    onOpenNoteEditor: (String) -> Unit,
    onQuickAddNote: () -> Unit,
    onOpenDocumentVault: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val moduleCards = listOf(
        HomeModuleCardSpec(
            title = stringResource(R.string.home_tile_password),
            value = uiState.passwordCount.toString(),
            subtitle = stringResource(R.string.home_card_passwords_sub),
            icon = Icons.Outlined.Password,
            onClick = onOpenPasswordVault
        ),
        HomeModuleCardSpec(
            title = stringResource(R.string.home_tile_finance),
            value = uiState.primaryBalanceFormatted ?: uiState.transactionCount.toString(),
            subtitle = stringResource(R.string.home_card_finance_sub, uiState.transactionCount),
            icon = Icons.Outlined.AccountBalanceWallet,
            onClick = onOpenFinanceTracker
        ),
        HomeModuleCardSpec(
            title = stringResource(R.string.home_tile_notes),
            value = uiState.noteCount.toString(),
            subtitle = stringResource(R.string.home_card_notes_sub),
            icon = Icons.Outlined.Description,
            onClick = onOpenPrivateNotes
        ),
        HomeModuleCardSpec(
            title = stringResource(R.string.home_tile_documents),
            value = uiState.documentCount.toString(),
            subtitle = stringResource(R.string.home_card_documents_sub),
            icon = Icons.Outlined.Folder,
            onClick = onOpenDocumentVault
        )
    )

    val dockItems = listOf(
        LiquidDockItem(stringResource(R.string.home_dock_home), Icons.Outlined.Home),
        LiquidDockItem(stringResource(R.string.home_tile_password), Icons.Outlined.Password),
        LiquidDockItem(stringResource(R.string.home_tile_finance), Icons.Outlined.AccountBalanceWallet),
        LiquidDockItem(stringResource(R.string.home_tile_notes), Icons.Outlined.Description),
        LiquidDockItem(stringResource(R.string.home_tile_documents), Icons.Outlined.Folder)
    )

    LiquidGlassScaffold(
        modifier = modifier,
        bottomBar = {
            LiquidBottomDock(
                selectedIndex = 0,
                items = dockItems,
                onSelect = { index ->
                    when (index) {
                        1 -> onOpenPasswordVault()
                        2 -> onOpenFinanceTracker()
                        3 -> onOpenPrivateNotes()
                        4 -> onOpenDocumentVault()
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // 1. Minimal Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = glass.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassIconButton(
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.home_cd_security_settings),
                        onClick = onOpenSecuritySettings
                    )
                    if (uiState.appLockEnabled) {
                        LiquidGlassIconButton(
                            icon = Icons.Outlined.Lock,
                            contentDescription = stringResource(R.string.home_cd_lock_vault),
                            onClick = { viewModel.lockVault() }
                        )
                    }
                }
            }

            // 2. Open Hero Summary
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val hasBalance = uiState.primaryBalanceFormatted != null
                Text(
                    text = if (hasBalance) {
                        stringResource(R.string.home_hero_balance_label)
                    } else {
                        stringResource(R.string.home_hero_total_items_label)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textSecondary
                )
                Text(
                    text = uiState.primaryBalanceFormatted
                        ?: stringResource(R.string.home_hero_total_items_value, uiState.totalItemCount),
                    style = MaterialTheme.typography.displayMedium,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.home_hero_breakdown,
                        uiState.passwordCount,
                        uiState.noteCount,
                        uiState.documentCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textMuted
                )
            }

            // 3. Brankas Anda (2x2 di potret, 4 sejajar di lanskap + Utility Row)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_deck_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )

                val cardRows = if (isLandscape) listOf(moduleCards) else moduleCards.chunked(2)
                cardRows.forEach { rowCards ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowCards.forEach { card ->
                            LiquidCrystalModuleCard(
                                title = card.title,
                                value = card.value,
                                subtitle = card.subtitle,
                                icon = card.icon,
                                onClick = card.onClick,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CompactUtilityTile(
                        title = stringResource(R.string.home_tile_tutorial),
                        icon = Icons.Outlined.Bookmarks,
                        onClick = onOpenTutorialLinks,
                        modifier = Modifier.weight(1f)
                    )
                    CompactUtilityTile(
                        title = stringResource(R.string.home_tile_categories),
                        icon = Icons.Outlined.Category,
                        onClick = onOpenCategories,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Aktivitas Terbaru (title outside card, grouped inset container)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_recent_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                LiquidGlassCard(
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.recentItems.isEmpty()) {
                        Text(
                            text = stringResource(R.string.home_recent_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                    } else {
                        uiState.recentItems.forEachIndexed { index, item ->
                            val icon = when (item.module) {
                                HomeRecentModule.PASSWORD -> Icons.Outlined.Password
                                HomeRecentModule.FINANCE -> Icons.Outlined.AccountBalanceWallet
                                HomeRecentModule.NOTE -> Icons.Outlined.Description
                                HomeRecentModule.DOCUMENT -> Icons.Outlined.Folder
                            }
                            val resolvedTitle = item.title
                                ?: item.fallbackTypeLabel
                                ?: stringResource(R.string.app_name)
                            val resolvedSubtitle = item.subtitle ?: when (item.module) {
                                HomeRecentModule.PASSWORD -> stringResource(R.string.home_recent_fallback_password)
                                HomeRecentModule.NOTE -> stringResource(R.string.home_recent_fallback_note)
                                HomeRecentModule.FINANCE -> stringResource(R.string.home_tile_finance)
                                HomeRecentModule.DOCUMENT -> stringResource(R.string.home_tile_documents)
                            }
                            LiquidSectionRow(
                                title = resolvedTitle,
                                subtitle = resolvedSubtitle,
                                icon = icon,
                                onClick = {
                                    when (item.module) {
                                        HomeRecentModule.PASSWORD -> onOpenPasswordEntry(item.id)
                                        HomeRecentModule.FINANCE -> onOpenFinanceTracker()
                                        HomeRecentModule.NOTE -> onOpenNoteEditor(item.id)
                                        HomeRecentModule.DOCUMENT -> onOpenDocumentVault()
                                    }
                                }
                            )
                            if (index < uiState.recentItems.lastIndex) {
                                HorizontalDivider(thickness = 0.75.dp, color = glass.specularBorderTop)
                            }
                        }
                    }
                }
            }

            // 5. Keamanan & Cadangan (title outside card, grouped inset container)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_section_security_backup),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary
                )
                LiquidGlassCard(
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LiquidSectionRow(
                        title = stringResource(R.string.home_row_app_lock_title),
                        subtitle = if (uiState.appLockEnabled) {
                            stringResource(R.string.home_row_app_lock_on_subtitle)
                        } else {
                            stringResource(R.string.home_row_app_lock_off_subtitle)
                        },
                        icon = Icons.Outlined.Fingerprint,
                        trailingText = if (uiState.appLockEnabled) {
                            stringResource(R.string.home_status_on)
                        } else {
                            stringResource(R.string.home_status_off)
                        },
                        onClick = onOpenSecuritySettings
                    )
                    HorizontalDivider(thickness = 0.75.dp, color = glass.specularBorderTop)
                    LiquidSectionRow(
                        title = stringResource(R.string.home_row_backup_title),
                        subtitle = stringResource(R.string.home_row_backup_subtitle),
                        icon = Icons.Outlined.Save,
                        onClick = onOpenBackupRestore
                    )
                }
            }

            Spacer(modifier = Modifier.height(innerPadding.calculateBottomPadding() + 16.dp))
        }
    }
}

private data class HomeModuleCardSpec(
    val title: String,
    val value: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
private fun CompactUtilityTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = VaultTheme.glass
    LiquidGlassCard(
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = glass.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = glass.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
