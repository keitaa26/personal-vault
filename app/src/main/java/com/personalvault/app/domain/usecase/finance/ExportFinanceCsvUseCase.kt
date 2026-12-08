package com.personalvault.app.domain.usecase.finance

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.MoneyFormatter
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Exports filtered finance records to RFC-4180 CSV only on explicit user action.
 */
class ExportFinanceCsvUseCase(
    private val dispatchers: DispatcherProvider
) {
    suspend fun execute(
        transactions: List<FinanceTransaction>,
        categoryNamesById: Map<String, String>,
        outputStream: OutputStream
    ): AppResult<Int> = withContext(dispatchers.io) {
        try {
            val writer = outputStream.bufferedWriter(Charsets.UTF_8)
            writer.appendLine("# Personal Vault Finance Report (Manual Record Only - Not Actual Bank Balance)")
            writer.appendLine("id,date_utc,type,amount_minor,formatted_amount,currency,category,description,notes")

            val formatter = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC)
            for (tx in transactions) {
                val dateUtc = formatter.format(Instant.ofEpochMilli(tx.transactionDateEpochMs))
                val formattedAmount = MoneyFormatter.formatMinorUnits(tx.amountMinor, tx.currencyCode)
                val categoryName = tx.categoryId?.let { categoryNamesById[it] }.orEmpty()
                val row = listOf(
                    tx.id,
                    dateUtc,
                    tx.type.name,
                    tx.amountMinor.toString(),
                    formattedAmount,
                    tx.currencyCode,
                    categoryName,
                    tx.description.orEmpty(),
                    tx.notes.orEmpty()
                ).joinToString(",") { csvCell(it) }
                writer.appendLine(row)
            }
            writer.flush()
            AppResult.Success(transactions.size)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    private fun csvCell(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@')) {
            "'$raw"
        } else {
            raw
        }
        val escaped = neutralized.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
