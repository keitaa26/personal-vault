package com.personalvault.app.domain.usecase.finance

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import com.personalvault.app.domain.repository.FinanceRepository

/**
 * Validates and persists a manual income or expense transaction.
 */
class SaveFinanceTransactionUseCase(
    private val financeRepository: FinanceRepository
) {
    suspend fun execute(
        transactionId: String?,
        categoryId: String?,
        type: FinanceTransactionType,
        amountMinor: Long?,
        currencyCode: String,
        transactionDateEpochMs: Long,
        description: String?,
        notes: String?
    ): AppResult<FinanceTransaction> {
        if (amountMinor == null || amountMinor <= 0L) {
            return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "amount",
                    reason = "Nominal harus lebih besar dari nol."
                )
            )
        }
        val normalizedCurrency = currencyCode.trim().uppercase()
        if (normalizedCurrency.length != 3 || !normalizedCurrency.all { it in 'A'..'Z' }) {
            return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "currencyCode",
                    reason = "Kode mata uang harus 3 huruf ISO 4217 (mis. IDR, USD)."
                )
            )
        }
        if (transactionDateEpochMs <= 0L) {
            return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "transactionDate",
                    reason = "Tanggal transaksi tidak valid."
                )
            )
        }

        return financeRepository.saveTransaction(
            transactionId = transactionId,
            categoryId = categoryId?.takeIf { it.isNotBlank() },
            type = type,
            amountMinor = amountMinor,
            currencyCode = normalizedCurrency,
            transactionDateEpochMs = transactionDateEpochMs,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }
        )
    }
}
