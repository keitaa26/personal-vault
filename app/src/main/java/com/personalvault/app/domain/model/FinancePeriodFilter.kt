package com.personalvault.app.domain.model

/**
 * Period filter options for finance summaries and transaction lists.
 */
enum class FinancePeriodFilter(val displayLabel: String) {
    ALL("Semua"),
    THIS_MONTH("Bulan Ini"),
    LAST_30_DAYS("30 Hari"),
    THIS_YEAR("Tahun Ini")
}
