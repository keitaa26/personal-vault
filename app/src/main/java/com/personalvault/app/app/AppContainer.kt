package com.personalvault.app.app

import android.content.Context
import com.personalvault.app.core.backup.BackupArchiveCodec
import com.personalvault.app.core.backup.VaultBackupManager
import com.personalvault.app.core.common.DefaultDispatcherProvider
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.data.CategoryRepositoryImpl
import com.personalvault.app.core.data.DocumentRepositoryImpl
import com.personalvault.app.core.data.FinanceRepositoryImpl
import com.personalvault.app.core.data.PasswordRepositoryImpl
import com.personalvault.app.core.data.PrivateNoteRepositoryImpl
import com.personalvault.app.core.data.TutorialLinkRepositoryImpl
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.datastore.AppPreferencesDataStore
import com.personalvault.app.core.platform.AndroidClipboardController
import com.personalvault.app.core.platform.BiometricAuthenticator
import com.personalvault.app.core.platform.ClipboardController
import com.personalvault.app.core.platform.ExternalUrlOpener
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.AndroidDeviceKeyStorage
import com.personalvault.app.core.security.BiometricKeyManager
import com.personalvault.app.core.security.CryptoService
import com.personalvault.app.core.security.DeviceKeyStorage
import com.personalvault.app.core.security.FileVaultKeyStoreRepository
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.InMemoryVaultSessionManager
import com.personalvault.app.core.security.KeyDerivation
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.UnlockRateLimiter
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.core.storage.EncryptedFileStore
import com.personalvault.app.domain.repository.CategoryRepository
import com.personalvault.app.domain.repository.DocumentRepository
import com.personalvault.app.domain.repository.FinanceRepository
import com.personalvault.app.domain.repository.PasswordRepository
import com.personalvault.app.domain.repository.PreferencesRepository
import com.personalvault.app.domain.repository.PrivateNoteRepository
import com.personalvault.app.domain.repository.TutorialLinkRepository
import com.personalvault.app.domain.usecase.backup.CreateEncryptedBackupUseCase
import com.personalvault.app.domain.usecase.backup.RestoreEncryptedBackupUseCase
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import com.personalvault.app.domain.usecase.documents.ImportDocumentUseCase
import com.personalvault.app.domain.usecase.documents.SearchDocumentsUseCase
import com.personalvault.app.domain.usecase.finance.CalculateFinanceSummaryUseCase
import com.personalvault.app.domain.usecase.finance.ExportFinanceCsvUseCase
import com.personalvault.app.domain.usecase.finance.SaveFinanceTransactionUseCase
import com.personalvault.app.domain.usecase.links.SaveTutorialLinkUseCase
import com.personalvault.app.domain.usecase.links.SearchTutorialLinksUseCase
import com.personalvault.app.domain.usecase.links.ValidateTutorialUrlUseCase
import com.personalvault.app.domain.usecase.notes.SavePrivateNoteUseCase
import com.personalvault.app.domain.usecase.notes.SearchPrivateNotesUseCase
import com.personalvault.app.domain.usecase.password.GeneratePasswordUseCase
import com.personalvault.app.domain.usecase.password.SavePasswordUseCase
import com.personalvault.app.domain.usecase.password.SearchPasswordEntriesUseCase
import com.personalvault.app.domain.usecase.password.VerifyReauthUseCase
import com.personalvault.app.domain.usecase.vault.BiometricUnlockUseCase
import com.personalvault.app.domain.usecase.vault.ChangeMasterPasswordUseCase
import com.personalvault.app.domain.usecase.vault.DeviceVaultBootstrapUseCase
import com.personalvault.app.domain.usecase.vault.LockVaultUseCase
import com.personalvault.app.domain.usecase.vault.RecoverVaultUseCase
import com.personalvault.app.domain.usecase.vault.SetupVaultUseCase
import com.personalvault.app.domain.usecase.vault.UnlockVaultUseCase
import java.io.File

/**
 * Manual dependency container for the single-module MVP.
 */
interface AppContainer {
    val dispatchers: DispatcherProvider
    val preferencesRepository: PreferencesRepository
    val vaultSessionManager: VaultSessionManager
    val clipboardController: ClipboardController
    val biometricAuthenticator: BiometricAuthenticator
    val externalUrlOpener: ExternalUrlOpener

    val categoryRepository: CategoryRepository
    val passwordRepository: PasswordRepository
    val tutorialLinkRepository: TutorialLinkRepository
    val financeRepository: FinanceRepository
    val privateNoteRepository: PrivateNoteRepository
    val documentRepository: DocumentRepository

    val setupVaultUseCase: SetupVaultUseCase
    val deviceVaultBootstrapUseCase: DeviceVaultBootstrapUseCase
    val unlockVaultUseCase: UnlockVaultUseCase
    val lockVaultUseCase: LockVaultUseCase
    val changeMasterPasswordUseCase: ChangeMasterPasswordUseCase
    val recoverVaultUseCase: RecoverVaultUseCase
    val biometricUnlockUseCase: BiometricUnlockUseCase

    val manageCategoriesUseCase: ManageCategoriesUseCase
    val generatePasswordUseCase: GeneratePasswordUseCase
    val savePasswordUseCase: SavePasswordUseCase
    val searchPasswordEntriesUseCase: SearchPasswordEntriesUseCase
    val verifyReauthUseCase: VerifyReauthUseCase

    val createEncryptedBackupUseCase: CreateEncryptedBackupUseCase
    val restoreEncryptedBackupUseCase: RestoreEncryptedBackupUseCase

    val validateTutorialUrlUseCase: ValidateTutorialUrlUseCase
    val saveTutorialLinkUseCase: SaveTutorialLinkUseCase
    val searchTutorialLinksUseCase: SearchTutorialLinksUseCase

    val saveFinanceTransactionUseCase: SaveFinanceTransactionUseCase
    val calculateFinanceSummaryUseCase: CalculateFinanceSummaryUseCase
    val exportFinanceCsvUseCase: ExportFinanceCsvUseCase

    val savePrivateNoteUseCase: SavePrivateNoteUseCase
    val searchPrivateNotesUseCase: SearchPrivateNotesUseCase

    val importDocumentUseCase: ImportDocumentUseCase
    val searchDocumentsUseCase: SearchDocumentsUseCase
}

class DefaultAppContainer(
    context: Context
) : AppContainer {
    private val appContext = context.applicationContext
    private val vaultDir = File(appContext.filesDir, "vault")

    override val dispatchers: DispatcherProvider = DefaultDispatcherProvider()

    override val preferencesRepository: PreferencesRepository by lazy {
        AppPreferencesDataStore(appContext)
    }

    override val clipboardController: ClipboardController by lazy {
        AndroidClipboardController(appContext)
    }

    override val biometricAuthenticator: BiometricAuthenticator by lazy {
        BiometricAuthenticator(appContext)
    }

    override val validateTutorialUrlUseCase: ValidateTutorialUrlUseCase by lazy {
        ValidateTutorialUrlUseCase()
    }

    override val externalUrlOpener: ExternalUrlOpener by lazy {
        ExternalUrlOpener(appContext, validateTutorialUrlUseCase)
    }

    private val randomProvider: SecureRandomProvider by lazy {
        SecureRandomProvider()
    }

    private val keyDerivation: KeyDerivation by lazy {
        KeyDerivation()
    }

    private val subkeyDeriver: HkdfSubkeyDeriver by lazy {
        HkdfSubkeyDeriver()
    }

    private val cryptoService: CryptoService by lazy {
        AesGcmCryptoService(randomProvider)
    }

    private val keyWrapping: KeyWrapping by lazy {
        KeyWrapping(
            randomProvider = randomProvider,
            keyDerivation = keyDerivation,
            cryptoService = cryptoService
        )
    }

    private val vaultKeyStoreRepository: VaultKeyStoreRepository by lazy {
        FileVaultKeyStoreRepository(vaultDir)
    }

    private val deviceKeyStorage: DeviceKeyStorage by lazy {
        AndroidDeviceKeyStorage(vaultDir)
    }

    private val biometricKeyManager: BiometricKeyManager by lazy {
        BiometricKeyManager(vaultDir)
    }

    private val unlockRateLimiter: UnlockRateLimiter by lazy {
        UnlockRateLimiter()
    }

    private val databaseManager: SqlCipherVaultDatabaseManager by lazy {
        SqlCipherVaultDatabaseManager(appContext)
    }

    private val backupArchiveCodec: BackupArchiveCodec by lazy {
        BackupArchiveCodec(
            randomProvider = randomProvider,
            keyWrapping = keyWrapping,
            cryptoService = cryptoService
        )
    }

    private val encryptedFileStore: EncryptedFileStore by lazy {
        EncryptedFileStore(
            vaultDir = vaultDir,
            randomProvider = randomProvider
        )
    }

    private val backupManager: VaultBackupManager by lazy {
        VaultBackupManager(
            vaultDir = vaultDir,
            keyStoreRepository = vaultKeyStoreRepository,
            databaseManager = databaseManager,
            onClearBiometricKey = { biometricKeyManager.clearBiometricEnrollment() },
            deviceKeyStorage = deviceKeyStorage
        )
    }

    override val vaultSessionManager: VaultSessionManager by lazy {
        InMemoryVaultSessionManager(
            initialState = VaultSessionState.LOCKED,
            subkeyDeriver = subkeyDeriver
        ).apply {
            addOnLockListener { databaseManager.close() }
            addOnLockListener { clipboardController.clear() }
            addOnLockListener { encryptedFileStore.clearPreviewTempFiles() }
        }
    }

    override val categoryRepository: CategoryRepository by lazy {
        CategoryRepositoryImpl(
            dispatchers = dispatchers,
            databaseManager = databaseManager,
            sessionManager = vaultSessionManager
        )
    }

    override val passwordRepository: PasswordRepository by lazy {
        PasswordRepositoryImpl(
            dispatchers = dispatchers,
            databaseManager = databaseManager,
            sessionManager = vaultSessionManager,
            cryptoService = cryptoService
        )
    }

    override val tutorialLinkRepository: TutorialLinkRepository by lazy {
        TutorialLinkRepositoryImpl(
            dispatchers = dispatchers,
            databaseManager = databaseManager,
            sessionManager = vaultSessionManager,
            cryptoService = cryptoService
        )
    }

    override val financeRepository: FinanceRepository by lazy {
        FinanceRepositoryImpl(
            dispatchers = dispatchers,
            databaseManager = databaseManager,
            sessionManager = vaultSessionManager,
            cryptoService = cryptoService
        )
    }

    override val privateNoteRepository: PrivateNoteRepository by lazy {
        PrivateNoteRepositoryImpl(
            dispatchers = dispatchers,
            databaseManager = databaseManager,
            sessionManager = vaultSessionManager,
            cryptoService = cryptoService
        )
    }

    override val documentRepository: DocumentRepository by lazy {
        DocumentRepositoryImpl(
            dispatchers = dispatchers,
            databaseManager = databaseManager,
            sessionManager = vaultSessionManager,
            cryptoService = cryptoService,
            fileStore = encryptedFileStore
        )
    }

    override val setupVaultUseCase: SetupVaultUseCase by lazy {
        SetupVaultUseCase(
            dispatchers = dispatchers,
            randomProvider = randomProvider,
            keyWrapping = keyWrapping,
            subkeyDeriver = subkeyDeriver,
            keyStoreRepository = vaultKeyStoreRepository,
            databaseHandle = databaseManager,
            sessionManager = vaultSessionManager
        )
    }

    override val deviceVaultBootstrapUseCase: DeviceVaultBootstrapUseCase by lazy {
        DeviceVaultBootstrapUseCase(
            dispatchers = dispatchers,
            randomProvider = randomProvider,
            subkeyDeriver = subkeyDeriver,
            keyWrapping = keyWrapping,
            deviceKeyStorage = deviceKeyStorage,
            keyStoreRepository = vaultKeyStoreRepository,
            databaseHandle = databaseManager,
            sessionManager = vaultSessionManager
        )
    }

    override val unlockVaultUseCase: UnlockVaultUseCase by lazy {
        UnlockVaultUseCase(
            dispatchers = dispatchers,
            keyWrapping = keyWrapping,
            subkeyDeriver = subkeyDeriver,
            keyStoreRepository = vaultKeyStoreRepository,
            databaseHandle = databaseManager,
            sessionManager = vaultSessionManager,
            rateLimiter = unlockRateLimiter
        )
    }

    override val lockVaultUseCase: LockVaultUseCase by lazy {
        LockVaultUseCase(
            sessionManager = vaultSessionManager,
            databaseHandle = databaseManager
        )
    }

    override val changeMasterPasswordUseCase: ChangeMasterPasswordUseCase by lazy {
        ChangeMasterPasswordUseCase(
            dispatchers = dispatchers,
            keyWrapping = keyWrapping,
            keyStoreRepository = vaultKeyStoreRepository,
            sessionManager = vaultSessionManager,
            onCredentialsChanged = { biometricKeyManager.clearBiometricEnrollment() }
        )
    }

    override val recoverVaultUseCase: RecoverVaultUseCase by lazy {
        RecoverVaultUseCase(
            dispatchers = dispatchers,
            randomProvider = randomProvider,
            keyWrapping = keyWrapping,
            keyStoreRepository = vaultKeyStoreRepository,
            sessionManager = vaultSessionManager,
            rateLimiter = unlockRateLimiter,
            onCredentialsChanged = { biometricKeyManager.clearBiometricEnrollment() }
        )
    }

    override val biometricUnlockUseCase: BiometricUnlockUseCase by lazy {
        BiometricUnlockUseCase(
            dispatchers = dispatchers,
            keyWrapping = keyWrapping,
            subkeyDeriver = subkeyDeriver,
            keyStoreRepository = vaultKeyStoreRepository,
            biometricKeyManager = biometricKeyManager,
            databaseHandle = databaseManager,
            sessionManager = vaultSessionManager,
            preferencesRepository = preferencesRepository,
            rateLimiter = unlockRateLimiter
        )
    }

    override val manageCategoriesUseCase: ManageCategoriesUseCase by lazy {
        ManageCategoriesUseCase(categoryRepository)
    }

    override val generatePasswordUseCase: GeneratePasswordUseCase by lazy {
        GeneratePasswordUseCase(randomProvider)
    }

    override val savePasswordUseCase: SavePasswordUseCase by lazy {
        SavePasswordUseCase(passwordRepository)
    }

    override val searchPasswordEntriesUseCase: SearchPasswordEntriesUseCase by lazy {
        SearchPasswordEntriesUseCase()
    }

    override val verifyReauthUseCase: VerifyReauthUseCase by lazy {
        VerifyReauthUseCase(
            dispatchers = dispatchers,
            keyWrapping = keyWrapping,
            keyStoreRepository = vaultKeyStoreRepository,
            sessionManager = vaultSessionManager
        )
    }

    override val createEncryptedBackupUseCase: CreateEncryptedBackupUseCase by lazy {
        CreateEncryptedBackupUseCase(
            dispatchers = dispatchers,
            sessionManager = vaultSessionManager,
            keyStoreRepository = vaultKeyStoreRepository,
            backupManager = backupManager,
            codec = backupArchiveCodec,
            deviceKeyStorage = deviceKeyStorage,
            keyWrapping = keyWrapping
        )
    }

    override val restoreEncryptedBackupUseCase: RestoreEncryptedBackupUseCase by lazy {
        RestoreEncryptedBackupUseCase(
            dispatchers = dispatchers,
            keyStoreRepository = vaultKeyStoreRepository,
            sessionManager = vaultSessionManager,
            preferencesRepository = preferencesRepository,
            backupManager = backupManager,
            codec = backupArchiveCodec,
            deviceKeyStorage = deviceKeyStorage,
            keyWrapping = keyWrapping
        )
    }

    override val saveTutorialLinkUseCase: SaveTutorialLinkUseCase by lazy {
        SaveTutorialLinkUseCase(
            validateUrlUseCase = validateTutorialUrlUseCase,
            tutorialLinkRepository = tutorialLinkRepository
        )
    }

    override val searchTutorialLinksUseCase: SearchTutorialLinksUseCase by lazy {
        SearchTutorialLinksUseCase()
    }

    override val saveFinanceTransactionUseCase: SaveFinanceTransactionUseCase by lazy {
        SaveFinanceTransactionUseCase(financeRepository)
    }

    override val calculateFinanceSummaryUseCase: CalculateFinanceSummaryUseCase by lazy {
        CalculateFinanceSummaryUseCase()
    }

    override val exportFinanceCsvUseCase: ExportFinanceCsvUseCase by lazy {
        ExportFinanceCsvUseCase(dispatchers)
    }

    override val savePrivateNoteUseCase: SavePrivateNoteUseCase by lazy {
        SavePrivateNoteUseCase(privateNoteRepository)
    }

    override val searchPrivateNotesUseCase: SearchPrivateNotesUseCase by lazy {
        SearchPrivateNotesUseCase()
    }

    override val importDocumentUseCase: ImportDocumentUseCase by lazy {
        ImportDocumentUseCase(documentRepository)
    }

    override val searchDocumentsUseCase: SearchDocumentsUseCase by lazy {
        SearchDocumentsUseCase()
    }
}
