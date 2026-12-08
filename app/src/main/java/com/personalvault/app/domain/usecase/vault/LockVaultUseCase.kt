package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.database.VaultDatabaseHandle
import com.personalvault.app.core.security.VaultSessionManager

/**
 * UC-03 / FL-04: Clears active session keys and closes the encrypted database.
 */
class LockVaultUseCase(
    private val sessionManager: VaultSessionManager,
    private val databaseHandle: VaultDatabaseHandle
) {
    fun execute() {
        sessionManager.lock()
        databaseHandle.close()
    }
}
