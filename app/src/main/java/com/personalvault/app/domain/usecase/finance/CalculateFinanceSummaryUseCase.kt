package com.personalvault.app.domain.usecase.finance

import com.personalvault.app.domain.model.CurrencySummary
import com.personalvault.app.domain.model.FinancePeriodFilter
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import java.time.Instant
import java.time.ZoneId

data class FinanceSummaryResult(
    val filteredTransactions: List<FinanceTransaction>,
    val summariesByCurrency: List<CurrencySummary>
)

/**
 * Filters transactions by period/category/type and computes integer balances per currency.
 */
class CalculateFinanceSummaryUseCase(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val zoneId: ZoneId = ZoneId.systemDefault()
) {
    fun execute(
        transactions: List<FinanceTransaction>,
        periodFilter: FinancePeriodFilter,
        selectedCategoryId: String?,
        selectedType: FinanceTransactionType?
    ): FinanceSummaryResult {
        val nowMs = clockMs()
        val nowZoned = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val thirtyDaysAgoMs = nowMs - 30L * 24L * 60L * 60L * 1_000L

        val filtered = transactions.filter { tx ->
            val matchesCategory = selectedCategoryId == null || tx.categoryId == selectedCategoryId
            val matchesType = selectedType == null || tx.type == selectedType
            val matchesPeriod = when (periodFilter) {
                FinancePeriodFilter.ALL -> true
                FinancePeriodFilter.LAST_30_DAYS -> tx.transactionDateEpochMs >= thirtyDaysAgoMs
                FinancePeriodFilter.THIS_MONTH -> {
                    val txDate = Instant.ofEpochMilli(tx.transactionDateEpochMs).atZone(zoneId)
                    txDate.year == nowZoned.year && txDate.monthValue == nowZoned.monthValue
                }
                FinancePeriodFilter.THIS_YEAR -> {
                    val txDate = Instant.ofEpochMilli(tx.transactionDateEpochMs).atZone(zoneId)
                    txDate.year == nowZoned.year
                }
            }
            matchesCategory && matchesType && matchesPeriod
        }

        val summaries = filtered
            .groupBy { it.currencyCode }
            .entries
            .sortedBy { if (it.key == "IDR") "" else it.key }
            .map { (currency, list) ->
                var income = 0L
                var expense = 0L
                val expenseByCategory = linkedMapOf<String?, Long>()
                for (tx in list) {
                    when (tx.type) {
                        FinanceTransactionType.INCOME -> income += tx.amountMinor
                        FinanceTransactionType.EXPENSE -> {
                            expense += tx.amountMinor
                            expenseByCategory[tx.categoryId] =
                                (expenseByCategory[tx.categoryId] ?: 0L) + tx.amountMinor
                        }
                    }
                }
                CurrencySummary(
                    currencyCode = currency,
                    totalIncomeMinor = income,
                    totalExpenseMinor = expense,
                    netBalanceMinor = income - expense,
                    transactionCount = list.size,
                    expenseByCategoryMinor = expenseByCategory
                )
            }

        return FinanceSummaryResult(
            filteredTransactions = filtered,
            summariesByCurrency = summaries
        )
    }
}
