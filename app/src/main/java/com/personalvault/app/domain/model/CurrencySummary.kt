package com.personalvault.app.domain.model

/**
 * Aggregated manual finance summary strictly scoped to a single ISO 4217 currency.
 */
data class CurrencySummary(
    val currencyCode: String,
    val totalIncomeMinor: Long,
    val totalExpenseMinor: Long,
    val netBalanceMinor: Long,
    val transactionCount: Int,
    val expenseByCategoryMinor: Map<String?, Long>
)
