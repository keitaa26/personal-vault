package com.personalvault.app.domain.model

/**
 * Domain model for a manual finance transaction using integer minor units.
 */
data class FinanceTransaction(
    val id: String,
    val categoryId: String?,
    val type: FinanceTransactionType,
    val amountMinor: Long,
    val currencyCode: String,
    val transactionDateEpochMs: Long,
    val description: String?,
    val notes: String?,
    val createdAt: Long,
    val updatedAt: Long
)
