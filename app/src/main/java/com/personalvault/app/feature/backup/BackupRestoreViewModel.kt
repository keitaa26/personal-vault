package com.personalvault.app.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.backup.BackupSummary
import com.personalvault.app.core.backup.StagedRestorePreview
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.usecase.backup.CreateEncryptedBackupUseCase
import com.personalvault.app.domain.usecase.backup.RestoreEncryptedBackupUseCase
import com.personalvault.app.domain.usecase.vault.PasswordPolicyValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream

data class BackupRestoreUiState(
    val restoreOnlyMode: Boolean = false,
    val isBusy: Boolean = false,
    val lastBackupSummary: BackupSummary? = null,
    val stagedPreview: StagedRestorePreview? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Coordinates UC-11 encrypted backup export and UC-12 staged atomic restore.
 */
class BackupRestoreViewModel(
    private val restoreOnlyMode: Boolean,
    private val createEncryptedBackupUseCase: CreateEncryptedBackupUseCase,
    private val restoreEncryptedBackupUseCase: RestoreEncryptedBackupUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupRestoreUiState(restoreOnlyMode = restoreOnlyMode))
    val uiState: StateFlow<BackupRestoreUiState> = _uiState.asStateFlow()

    private var pendingBackupPassword: CharArray? = null
    private var pendingBackupConfirm: CharArray? = null

    fun prepareBackupPassword(password: String, confirm: String): Boolean {
        val pwChars = password.toCharArray()
        val cfChars = confirm.toCharArray()
        val error = PasswordPolicyValidator.validateBackupPassword(pwChars, cfChars)
        if (error != null) {
            pwChars.fill('\u0000')
            cfChars.fill('\u0000')
            _uiState.update { it.copy(errorMessage = error.reason) }
            return false
        }
        clearPendingBackupPasswords()
        pendingBackupPassword = pwChars
        pendingBackupConfirm = cfChars
        _uiState.update { it.copy(errorMessage = null) }
        return true
    }

    fun clearPendingBackupPasswords() {
        pendingBackupPassword?.fill('\u0000')
        pendingBackupPassword = null
        pendingBackupConfirm?.fill('\u0000')
        pendingBackupConfirm = null
    }

    fun executeBackupToStream(outputStream: OutputStream) {
        val pw = pendingBackupPassword
        val cf = pendingBackupConfirm
        if (pw == null || cf == null) {
            runCatching { outputStream.close() }
            _uiState.update { it.copy(errorMessage = "Password backup tidak tersedia.") }
            return
        }

        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            try {
                val result = outputStream.use { stream ->
                    createEncryptedBackupUseCase.execute(
                        backupPassword = pw.copyOf(),
                        confirmBackupPassword = cf.copyOf(),
                        outputStream = stream
                    )
                }
                clearPendingBackupPasswords()
                when (result) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(
                            isBusy = false,
                            lastBackupSummary = result.value,
                            statusMessage = "Backup terenkripsi selesai (${result.value.fileCount} file).",
                            errorMessage = null
                        )
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(isBusy = false, errorMessage = mapBackupError(result.error))
                    }
                }
            } catch (_: Exception) {
                clearPendingBackupPasswords()
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Gagal menulis file backup.")
                }
            }
        }
    }

    fun stageRestoreFromStream(inputStream: InputStream, backupPassword: String) {
        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        val pwChars = backupPassword.toCharArray()
        viewModelScope.launch {
            try {
                val result = inputStream.use { stream ->
                    restoreEncryptedBackupUseCase.stageBackup(stream, pwChars)
                }
                when (result) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(
                            isBusy = false,
                            stagedPreview = result.value,
                            errorMessage = null
                        )
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(isBusy = false, errorMessage = mapBackupError(result.error))
                    }
                }
            } catch (_: Exception) {
                pwChars.fill('\u0000')
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Gagal membaca file backup.")
                }
            }
        }
    }

    fun confirmStagedRestore() {
        val preview = _uiState.value.stagedPreview ?: return
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = restoreEncryptedBackupUseCase.commitRestore(preview.stagingId)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isBusy = false,
                        stagedPreview = null,
                        statusMessage = "Restore berhasil. Data brankas dari backup siap digunakan.",
                        errorMessage = null
                    )
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = mapBackupError(result.error)
                    )
                }
            }
        }
    }

    fun discardStagedRestore() {
        val preview = _uiState.value.stagedPreview ?: return
        _uiState.update { it.copy(stagedPreview = null) }
        viewModelScope.launch {
            restoreEncryptedBackupUseCase.discardRestore(preview.stagingId)
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun mapBackupError(error: VaultError): String = when (error) {
        is VaultError.InvalidInput -> error.reason
        is VaultError.AuthenticationFailed -> "Password backup salah."
        is VaultError.BackupVersionUnsupported -> "Versi file backup tidak didukung oleh aplikasi ini."
        is VaultError.BackupInvalid -> "File backup rusak, tidak valid, atau gagal verifikasi integritas."
        is VaultError.StorageUnavailable -> "Penyimpanan tidak dapat diakses."
        is VaultError.VaultLocked -> "Vault harus dalam keadaan terbuka untuk membuat backup."
        else -> "Operasi backup/restore gagal."
    }

    override fun onCleared() {
        clearPendingBackupPasswords()
        _uiState.value.stagedPreview?.let { preview ->
            viewModelScope.launch {
                restoreEncryptedBackupUseCase.discardRestore(preview.stagingId)
            }
        }
        super.onCleared()
    }

    class Factory(
        private val restoreOnlyMode: Boolean,
        private val createEncryptedBackupUseCase: CreateEncryptedBackupUseCase,
        private val restoreEncryptedBackupUseCase: RestoreEncryptedBackupUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BackupRestoreViewModel(
                restoreOnlyMode = restoreOnlyMode,
                createEncryptedBackupUseCase = createEncryptedBackupUseCase,
                restoreEncryptedBackupUseCase = restoreEncryptedBackupUseCase
            ) as T
        }
    }
}
