package com.personalvault.app.domain.model

/**
 * Type of manual financial transaction.
 */
enum class FinanceTransactionType(val displayLabel: String) {
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran")
}
