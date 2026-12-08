package com.personalvault.app.domain.usecase.finance

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.FinancePeriodFilter
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import com.personalvault.app.domain.model.MoneyFormatter
import com.personalvault.app.domain.repository.FinanceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceUseCasesTest {

    private class TestDispatcherProvider : DispatcherProvider {
        private val d = UnconfinedTestDispatcher()
        override val io: CoroutineDispatcher = d
        override val default: CoroutineDispatcher = d
        override val main: CoroutineDispatcher = d
    }

    private class FakeFinanceRepository : FinanceRepository {
        val items = linkedMapOf<String, FinanceTransaction>()
        private val flow = MutableStateFlow<List<FinanceTransaction>>(emptyList())

        override fun observeTransactions(): Flow<List<FinanceTransaction>> = flow

        override suspend fun getTransactionById(transactionId: String): AppResult<FinanceTransaction> =
            items[transactionId]?.let { AppResult.Success(it) }
                ?: AppResult.Failure(VaultError.InvalidInput(reason = "Missing"))

        override suspend fun saveTransaction(
            transactionId: String?,
            categoryId: String?,
            type: FinanceTransactionType,
            amountMinor: Long,
            currencyCode: String,
            transactionDateEpochMs: Long,
            description: String?,
            notes: String?
        ): AppResult<FinanceTransaction> {
            val id = transactionId ?: UUID.randomUUID().toString()
            val tx = FinanceTransaction(
                id = id,
                categoryId = categoryId,
                type = type,
                amountMinor = amountMinor,
                currencyCode = currencyCode,
                transactionDateEpochMs = transactionDateEpochMs,
                description = description,
                notes = notes,
                createdAt = 1L,
                updatedAt = 1L
            )
            items[id] = tx
            flow.value = items.values.toList()
            return AppResult.Success(tx)
        }

        override suspend fun deleteTransaction(transactionId: String): AppResult<Unit> {
            items.remove(transactionId)
            flow.value = items.values.toList()
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun moneyFormatter_parsesAndFormatsExactMinorUnitsWithoutFloatingPoint() {
        assertEquals(150_000L, MoneyFormatter.parseMinorUnits("150000", "IDR"))
        assertNull(MoneyFormatter.parseMinorUnits("150.50", "IDR"))
        assertNull(MoneyFormatter.parseMinorUnits("0", "IDR"))
        assertEquals("IDR 150.000", MoneyFormatter.formatMinorUnits(150_000L, "IDR"))
        assertEquals("-IDR 25.000", MoneyFormatter.formatMinorUnits(-25_000L, "IDR"))

        assertEquals(1250L, MoneyFormatter.parseMinorUnits("12.50", "USD"))
        assertEquals(1250L, MoneyFormatter.parseMinorUnits("12,5", "USD"))
        assertEquals("USD 1,234.50", MoneyFormatter.formatMinorUnits(123_450L, "USD"))
    }

    @Test
    fun saveFinanceTransaction_rejectsInvalidAmountsAndCurrencies() = runTest {
        val useCase = SaveFinanceTransactionUseCase(FakeFinanceRepository())
        val dateMs = LocalDate.of(2026, 12, 8).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        assertTrue(
            useCase.execute(null, null, FinanceTransactionType.EXPENSE, 0L, "IDR", dateMs, null, null)
                is AppResult.Failure
        )
        assertTrue(
            useCase.execute(null, null, FinanceTransactionType.EXPENSE, 100L, "ID", dateMs, null, null)
                is AppResult.Failure
        )
        val valid = useCase.execute(null, "cat-1", FinanceTransactionType.INCOME, 500_000L, "idr", dateMs, "Bonus", null)
        assertTrue(valid is AppResult.Success)
        assertEquals("IDR", (valid as AppResult.Success).value.currencyCode)
    }

    @Test
    fun calculateSummary_groupsByCurrencyWithoutMixingAndFiltersPeriod() {
        val dec8 = LocalDate.of(2026, 12, 8).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val nov1 = LocalDate.of(2026, 11, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val calc = CalculateFinanceSummaryUseCase(clockMs = { dec8 }, zoneId = ZoneOffset.UTC)

        val txs = listOf(
            FinanceTransaction("1", "food", FinanceTransactionType.INCOME, 5_000_000L, "IDR", dec8, "Gaji", null, 1, 1),
            FinanceTransaction("2", "food", FinanceTransactionType.EXPENSE, 200_000L, "IDR", dec8, "Makan", null, 1, 1),
            FinanceTransaction("3", "dev", FinanceTransactionType.EXPENSE, 1_500L, "USD", dec8, "Hosting", null, 1, 1),
            FinanceTransaction("4", "food", FinanceTransactionType.EXPENSE, 100_000L, "IDR", nov1, "Bulan lalu", null, 1, 1)
        )

        val thisMonth = calc.execute(txs, FinancePeriodFilter.THIS_MONTH, null, null)
        assertEquals(3, thisMonth.filteredTransactions.size)
        assertEquals(2, thisMonth.summariesByCurrency.size)

        val idrSummary = thisMonth.summariesByCurrency.first { it.currencyCode == "IDR" }
        assertEquals(5_000_000L, idrSummary.totalIncomeMinor)
        assertEquals(200_000L, idrSummary.totalExpenseMinor)
        assertEquals(4_800_000L, idrSummary.netBalanceMinor)

        val usdSummary = thisMonth.summariesByCurrency.first { it.currencyCode == "USD" }
        assertEquals(0L, usdSummary.totalIncomeMinor)
        assertEquals(1_500L, usdSummary.totalExpenseMinor)
        assertEquals(-1_500L, usdSummary.netBalanceMinor)
    }

    @Test
    fun exportFinanceCsv_escapesFormulaPrefixAndIncludesDisclaimer() = runTest {
        val export = ExportFinanceCsvUseCase(TestDispatcherProvider())
        val dec8 = LocalDate.of(2026, 12, 8).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val tx = FinanceTransaction(
            id = "tx-1",
            categoryId = "c1",
            type = FinanceTransactionType.EXPENSE,
            amountMinor = 50_000L,
            currencyCode = "IDR",
            transactionDateEpochMs = dec8,
            description = "=SUM(A1)",
            notes = "Quote \"note\"",
            createdAt = 1,
            updatedAt = 1
        )
        val out = ByteArrayOutputStream()
        val result = export.execute(listOf(tx), mapOf("c1" to "Makan"), out)
        assertTrue(result is AppResult.Success)
        val csv = out.toString(Charsets.UTF_8.name())
        assertTrue(csv.contains("Manual Record Only"))
        assertTrue(csv.contains("\"'=SUM(A1)\""))
        assertTrue(csv.contains("\"Quote \"\"note\"\"\""))
    }
}
