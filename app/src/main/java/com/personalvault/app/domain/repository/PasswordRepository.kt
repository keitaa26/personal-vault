package com.personalvault.app.domain.repository

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.domain.model.PasswordEntrySecret
import com.personalvault.app.domain.model.PasswordEntrySummary
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for Password Vault CRUD operations.
 */
interface PasswordRepository {
    fun observeSummaries(): Flow<List<PasswordEntrySummary>>
    suspend fun getDecryptedEntry(entryId: String): AppResult<PasswordEntrySecret>
    suspend fun saveEntry(
        entryId: String?,
        categoryId: String?,
        serviceName: String,
        username: String?,
        password: CharArray,
        loginUrl: String?,
        notes: String?
    ): AppResult<PasswordEntrySummary>
    suspend fun deleteEntry(entryId: String): AppResult<Unit>
}
