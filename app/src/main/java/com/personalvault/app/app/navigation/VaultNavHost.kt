package com.personalvault.app.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.personalvault.app.app.AppContainer
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.feature.backup.BackupRestoreScreen
import com.personalvault.app.feature.backup.BackupRestoreViewModel
import com.personalvault.app.feature.categories.CategoriesScreen
import com.personalvault.app.feature.categories.CategoriesViewModel
import com.personalvault.app.feature.documents.DocumentVaultScreen
import com.personalvault.app.feature.documents.DocumentVaultViewModel
import com.personalvault.app.feature.finance.FinanceTrackerScreen
import com.personalvault.app.feature.finance.FinanceTrackerViewModel
import com.personalvault.app.feature.home.HomeScreen
import com.personalvault.app.feature.home.HomeViewModel
import com.personalvault.app.feature.links.TutorialLinksScreen
import com.personalvault.app.feature.links.TutorialLinksViewModel
import com.personalvault.app.feature.notes.PrivateNoteEditorScreen
import com.personalvault.app.feature.notes.PrivateNoteEditorViewModel
import com.personalvault.app.feature.notes.PrivateNotesScreen
import com.personalvault.app.feature.notes.PrivateNotesViewModel
import com.personalvault.app.feature.onboarding.SetupVaultScreen
import com.personalvault.app.feature.onboarding.SetupVaultViewModel
import com.personalvault.app.feature.passwords.PasswordDetailScreen
import com.personalvault.app.feature.passwords.PasswordDetailViewModel
import com.personalvault.app.feature.passwords.PasswordEditorScreen
import com.personalvault.app.feature.passwords.PasswordEditorViewModel
import com.personalvault.app.feature.passwords.PasswordVaultScreen
import com.personalvault.app.feature.passwords.PasswordVaultViewModel
import com.personalvault.app.feature.settings.SecuritySettingsScreen
import com.personalvault.app.feature.settings.SecuritySettingsViewModel
import com.personalvault.app.feature.unlock.UnlockVaultScreen
import com.personalvault.app.feature.unlock.UnlockVaultViewModel

/**
 * Root navigation graph driven by the in-memory vault session state.
 */
@Composable
fun VaultNavHost(
    container: AppContainer,
    sessionState: VaultSessionState,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val startDestination = sessionState.toDestination().route

    LaunchedEffect(sessionState) {
        val currentRoute = navController.currentBackStackEntry?.destination?.route
        val targetRoute = when (sessionState) {
            VaultSessionState.NOT_INITIALIZED,
            VaultSessionState.LOCKED -> VaultDestination.UNLOCK.route
            VaultSessionState.UNLOCKED -> {
                if (currentRoute in UNLOCKED_ROUTES) {
                    currentRoute
                } else {
                    VaultDestination.HOME.route
                }
            }
        }

        if (targetRoute != null && currentRoute != targetRoute) {
            navController.navigate(targetRoute) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(VaultDestination.SETUP.route) {
            val setupViewModel: SetupVaultViewModel = viewModel(
                factory = SetupVaultViewModel.Factory(container.setupVaultUseCase)
            )
            SetupVaultScreen(
                viewModel = setupViewModel,
                onRestoreFromBackup = {
                    navController.navigate(VaultDestination.RESTORE_ONBOARDING.route) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(VaultDestination.RESTORE_ONBOARDING.route) {
            val backupViewModel: BackupRestoreViewModel = viewModel(
                factory = BackupRestoreViewModel.Factory(
                    restoreOnlyMode = true,
                    createEncryptedBackupUseCase = container.createEncryptedBackupUseCase,
                    restoreEncryptedBackupUseCase = container.restoreEncryptedBackupUseCase
                )
            )
            BackupRestoreScreen(
                viewModel = backupViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(VaultDestination.UNLOCK.route) {
            val unlockViewModel: UnlockVaultViewModel = viewModel(
                factory = unlockViewModelFactory(container)
            )
            UnlockVaultScreen(
                viewModel = unlockViewModel,
                biometricAuthenticator = container.biometricAuthenticator
            )
        }
        composable(VaultDestination.HOME.route) {
            val homeViewModel: HomeViewModel = viewModel(
                factory = homeViewModelFactory(container)
            )
            HomeScreen(
                viewModel = homeViewModel,
                onOpenPasswordVault = {
                    navController.navigate(VaultDestination.PASSWORDS.route) {
                        launchSingleTop = true
                    }
                },
                onOpenPasswordEntry = { entryId ->
                    navController.navigate(VaultDestination.passwordDetailRoute(entryId)) {
                        launchSingleTop = true
                    }
                },
                onQuickAddPassword = {
                    navController.navigate(VaultDestination.passwordEditorRoute(null)) {
                        launchSingleTop = true
                    }
                },
                onOpenTutorialLinks = {
                    navController.navigate(VaultDestination.LINKS.route) {
                        launchSingleTop = true
                    }
                },
                onOpenFinanceTracker = {
                    navController.navigate(VaultDestination.FINANCE.route) {
                        launchSingleTop = true
                    }
                },
                onOpenPrivateNotes = {
                    navController.navigate(VaultDestination.NOTES.route) {
                        launchSingleTop = true
                    }
                },
                onOpenNoteEditor = { noteId ->
                    navController.navigate(VaultDestination.noteEditorRoute(noteId)) {
                        launchSingleTop = true
                    }
                },
                onQuickAddNote = {
                    navController.navigate(VaultDestination.noteEditorRoute(null)) {
                        launchSingleTop = true
                    }
                },
                onOpenDocumentVault = {
                    navController.navigate(VaultDestination.DOCUMENTS.route) {
                        launchSingleTop = true
                    }
                },
                onOpenCategories = {
                    navController.navigate(VaultDestination.categoriesRoute(VaultModuleType.PASSWORD)) {
                        launchSingleTop = true
                    }
                },
                onOpenBackupRestore = {
                    navController.navigate(VaultDestination.BACKUP_RESTORE.route) {
                        launchSingleTop = true
                    }
                },
                onOpenSecuritySettings = {
                    navController.navigate(VaultDestination.SECURITY_SETTINGS.route) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(VaultDestination.PASSWORDS.route) {
            val vaultViewModel: PasswordVaultViewModel = viewModel(
                factory = PasswordVaultViewModel.Factory(
                    passwordRepository = container.passwordRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    searchPasswordEntriesUseCase = container.searchPasswordEntriesUseCase
                )
            )
            PasswordVaultScreen(
                viewModel = vaultViewModel,
                onBack = { navController.popBackStack() },
                onAddPassword = {
                    navController.navigate(VaultDestination.passwordEditorRoute(null))
                },
                onOpenEntry = { entryId ->
                    navController.navigate(VaultDestination.passwordDetailRoute(entryId))
                },
                onOpenCategories = {
                    navController.navigate(VaultDestination.categoriesRoute(VaultModuleType.PASSWORD))
                }
            )
        }
        composable(
            route = VaultDestination.PASSWORD_DETAIL.route,
            arguments = listOf(navArgument("entryId") { type = NavType.StringType })
        ) { backStackEntry ->
            val entryId = backStackEntry.arguments?.getString("entryId").orEmpty()
            val detailViewModel: PasswordDetailViewModel = viewModel(
                factory = PasswordDetailViewModel.Factory(
                    entryId = entryId,
                    passwordRepository = container.passwordRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    clipboardController = container.clipboardController,
                    preferencesRepository = container.preferencesRepository
                )
            )
            PasswordDetailScreen(
                viewModel = detailViewModel,
                onBack = { navController.popBackStack() },
                onEdit = { id ->
                    navController.navigate(VaultDestination.passwordEditorRoute(id))
                }
            )
        }
        composable(
            route = VaultDestination.PASSWORD_EDITOR.route,
            arguments = listOf(
                navArgument("entryId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val entryId = backStackEntry.arguments?.getString("entryId")
            val editorViewModel: PasswordEditorViewModel = viewModel(
                factory = PasswordEditorViewModel.Factory(
                    entryId = entryId,
                    passwordRepository = container.passwordRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    savePasswordUseCase = container.savePasswordUseCase,
                    generatePasswordUseCase = container.generatePasswordUseCase
                )
            )
            PasswordEditorScreen(
                viewModel = editorViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(VaultDestination.LINKS.route) {
            val linksViewModel: TutorialLinksViewModel = viewModel(
                factory = TutorialLinksViewModel.Factory(
                    tutorialLinkRepository = container.tutorialLinkRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    saveTutorialLinkUseCase = container.saveTutorialLinkUseCase,
                    searchTutorialLinksUseCase = container.searchTutorialLinksUseCase,
                    externalUrlOpener = container.externalUrlOpener
                )
            )
            TutorialLinksScreen(
                viewModel = linksViewModel,
                onBack = { navController.popBackStack() },
                onOpenCategories = {
                    navController.navigate(VaultDestination.categoriesRoute(VaultModuleType.TUTORIAL))
                }
            )
        }
        composable(VaultDestination.FINANCE.route) {
            val financeViewModel: FinanceTrackerViewModel = viewModel(
                factory = FinanceTrackerViewModel.Factory(
                    financeRepository = container.financeRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    saveFinanceTransactionUseCase = container.saveFinanceTransactionUseCase,
                    calculateFinanceSummaryUseCase = container.calculateFinanceSummaryUseCase,
                    exportFinanceCsvUseCase = container.exportFinanceCsvUseCase
                )
            )
            FinanceTrackerScreen(
                viewModel = financeViewModel,
                onBack = { navController.popBackStack() },
                onOpenCategories = {
                    navController.navigate(VaultDestination.categoriesRoute(VaultModuleType.FINANCE))
                }
            )
        }
        composable(VaultDestination.NOTES.route) {
            val notesViewModel: PrivateNotesViewModel = viewModel(
                factory = PrivateNotesViewModel.Factory(
                    privateNoteRepository = container.privateNoteRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    searchPrivateNotesUseCase = container.searchPrivateNotesUseCase
                )
            )
            PrivateNotesScreen(
                viewModel = notesViewModel,
                onBack = { navController.popBackStack() },
                onAddNote = {
                    navController.navigate(VaultDestination.noteEditorRoute(null))
                },
                onOpenNote = { noteId ->
                    navController.navigate(VaultDestination.noteEditorRoute(noteId))
                },
                onOpenCategories = {
                    navController.navigate(VaultDestination.categoriesRoute(VaultModuleType.NOTE))
                }
            )
        }
        composable(
            route = VaultDestination.NOTE_EDITOR.route,
            arguments = listOf(
                navArgument("noteId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId")
            val editorViewModel: PrivateNoteEditorViewModel = viewModel(
                factory = PrivateNoteEditorViewModel.Factory(
                    noteId = noteId,
                    privateNoteRepository = container.privateNoteRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    savePrivateNoteUseCase = container.savePrivateNoteUseCase
                )
            )
            PrivateNoteEditorScreen(
                viewModel = editorViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(VaultDestination.DOCUMENTS.route) {
            val docViewModel: DocumentVaultViewModel = viewModel(
                factory = DocumentVaultViewModel.Factory(
                    documentRepository = container.documentRepository,
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    importDocumentUseCase = container.importDocumentUseCase,
                    searchDocumentsUseCase = container.searchDocumentsUseCase
                )
            )
            DocumentVaultScreen(
                viewModel = docViewModel,
                onBack = { navController.popBackStack() },
                onOpenCategories = {
                    navController.navigate(VaultDestination.categoriesRoute(VaultModuleType.DOCUMENT))
                }
            )
        }
        composable(
            route = VaultDestination.CATEGORIES.route,
            arguments = listOf(navArgument("moduleType") { type = NavType.StringType })
        ) { backStackEntry ->
            val rawModule = backStackEntry.arguments?.getString("moduleType")
            val moduleType = rawModule?.let { name ->
                VaultModuleType.entries.firstOrNull { it.name == name }
            } ?: VaultModuleType.PASSWORD
            val categoriesViewModel: CategoriesViewModel = viewModel(
                factory = CategoriesViewModel.Factory(
                    manageCategoriesUseCase = container.manageCategoriesUseCase,
                    moduleType = moduleType
                )
            )
            CategoriesScreen(
                viewModel = categoriesViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(VaultDestination.BACKUP_RESTORE.route) {
            val backupViewModel: BackupRestoreViewModel = viewModel(
                factory = BackupRestoreViewModel.Factory(
                    restoreOnlyMode = false,
                    createEncryptedBackupUseCase = container.createEncryptedBackupUseCase,
                    restoreEncryptedBackupUseCase = container.restoreEncryptedBackupUseCase
                )
            )
            BackupRestoreScreen(
                viewModel = backupViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(VaultDestination.SECURITY_SETTINGS.route) {
            val settingsViewModel: SecuritySettingsViewModel = viewModel(
                factory = SecuritySettingsViewModel.Factory(
                    preferencesRepository = container.preferencesRepository,
                    biometricAuthenticator = container.biometricAuthenticator
                )
            )
            SecuritySettingsScreen(
                viewModel = settingsViewModel,
                biometricAuthenticator = container.biometricAuthenticator,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

private fun homeViewModelFactory(container: AppContainer): HomeViewModel.Factory =
    HomeViewModel.Factory(
        lockVaultUseCase = container.lockVaultUseCase,
        preferencesRepository = container.preferencesRepository,
        passwordRepository = container.passwordRepository,
        financeRepository = container.financeRepository,
        privateNoteRepository = container.privateNoteRepository,
        documentRepository = container.documentRepository,
        tutorialLinkRepository = container.tutorialLinkRepository
    )

private fun unlockViewModelFactory(container: AppContainer): UnlockVaultViewModel.Factory =
    UnlockVaultViewModel.Factory(
        deviceVaultBootstrapUseCase = container.deviceVaultBootstrapUseCase,
        biometricAuthenticator = container.biometricAuthenticator,
        preferencesRepository = container.preferencesRepository
    )

private val UNLOCKED_ROUTES = setOf(
    VaultDestination.HOME.route,
    VaultDestination.PASSWORDS.route,
    VaultDestination.PASSWORD_DETAIL.route,
    VaultDestination.PASSWORD_EDITOR.route,
    VaultDestination.LINKS.route,
    VaultDestination.FINANCE.route,
    VaultDestination.NOTES.route,
    VaultDestination.NOTE_EDITOR.route,
    VaultDestination.DOCUMENTS.route,
    VaultDestination.CATEGORIES.route,
    VaultDestination.BACKUP_RESTORE.route,
    VaultDestination.SECURITY_SETTINGS.route
)

private fun VaultSessionState.toDestination(): VaultDestination = when (this) {
    VaultSessionState.NOT_INITIALIZED,
    VaultSessionState.LOCKED -> VaultDestination.UNLOCK
    VaultSessionState.UNLOCKED -> VaultDestination.HOME
}
