package com.personalvault.app.domain.repository

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for Finance Tracker CRUD operations.
 */
interface FinanceRepository {
    fun observeTransactions(): Flow<List<FinanceTransaction>>
    suspend fun getTransactionById(transactionId: String): AppResult<FinanceTransaction>
    suspend fun saveTransaction(
        transactionId: String?,
        categoryId: String?,
        type: FinanceTransactionType,
        amountMinor: Long,
        currencyCode: String,
        transactionDateEpochMs: Long,
        description: String?,
        notes: String?
    ): AppResult<FinanceTransaction>
    suspend fun deleteTransaction(transactionId: String): AppResult<Unit>
}
