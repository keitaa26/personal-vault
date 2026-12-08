package com.personalvault.app.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.CurrencySummary
import com.personalvault.app.domain.model.FinancePeriodFilter
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import com.personalvault.app.domain.model.MoneyFormatter
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.FinanceRepository
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import com.personalvault.app.domain.usecase.finance.CalculateFinanceSummaryUseCase
import com.personalvault.app.domain.usecase.finance.ExportFinanceCsvUseCase
import com.personalvault.app.domain.usecase.finance.SaveFinanceTransactionUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.OutputStream
import java.time.LocalDate
import java.time.ZoneOffset

data class FinanceTrackerUiState(
    val transactions: List<FinanceTransaction> = emptyList(),
    val summariesByCurrency: List<CurrencySummary> = emptyList(),
    val categories: List<Category> = emptyList(),
    val periodFilter: FinancePeriodFilter = FinancePeriodFilter.ALL,
    val selectedCategoryId: String? = null,
    val selectedType: FinanceTransactionType? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

/**
 * Coordinates UC-06 manual finance tracking, summaries, and user-initiated CSV exports.
 */
class FinanceTrackerViewModel(
    private val financeRepository: FinanceRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val saveFinanceTransactionUseCase: SaveFinanceTransactionUseCase,
    private val calculateFinanceSummaryUseCase: CalculateFinanceSummaryUseCase,
    private val exportFinanceCsvUseCase: ExportFinanceCsvUseCase
) : ViewModel() {

    private val periodFlow = MutableStateFlow(FinancePeriodFilter.ALL)
    private val categoryFlow = MutableStateFlow<String?>(null)
    private val typeFlow = MutableStateFlow<FinanceTransactionType?>(null)

    private val _uiState = MutableStateFlow(FinanceTrackerUiState())
    val uiState: StateFlow<FinanceTrackerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(VaultModuleType.FINANCE)
            combine(
                financeRepository.observeTransactions(),
                manageCategoriesUseCase.observeCategories(VaultModuleType.FINANCE),
                periodFlow,
                categoryFlow,
                typeFlow
            ) { allTx, categories, period, categoryId, type ->
                val result = calculateFinanceSummaryUseCase.execute(
                    transactions = allTx,
                    periodFilter = period,
                    selectedCategoryId = categoryId,
                    selectedType = type
                )
                _uiState.value.copy(
                    transactions = result.filteredTransactions,
                    summariesByCurrency = result.summariesByCurrency,
                    categories = categories,
                    periodFilter = period,
                    selectedCategoryId = categoryId,
                    selectedType = type,
                    isLoading = false
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun onPeriodSelected(period: FinancePeriodFilter) {
        periodFlow.value = period
    }

    fun onCategorySelected(categoryId: String?) {
        categoryFlow.update { current -> if (current == categoryId) null else categoryId }
    }

    fun onTypeSelected(type: FinanceTransactionType?) {
        typeFlow.update { current -> if (current == type) null else type }
    }

    fun saveTransaction(
        transactionId: String?,
        categoryId: String?,
        type: FinanceTransactionType,
        rawAmount: String,
        currencyCode: String,
        dateIso: String,
        description: String?,
        notes: String?,
        onSaved: () -> Unit
    ) {
        if (_uiState.value.isSaving) return
        val amountMinor = MoneyFormatter.parseMinorUnits(rawAmount, currencyCode)
        val parsedDateMs = parseIsoDateEpochMs(dateIso)
        if (parsedDateMs == null) {
            _uiState.update {
                it.copy(errorMessage = "Format tanggal harus YYYY-MM-DD (mis. 2026-12-08).")
            }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            val result = saveFinanceTransactionUseCase.execute(
                transactionId = transactionId,
                categoryId = categoryId,
                type = type,
                amountMinor = amountMinor,
                currencyCode = currencyCode,
                transactionDateEpochMs = parsedDateMs,
                description = description,
                notes = notes
            )
            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = null,
                            statusMessage = "Transaksi disimpan."
                        )
                    }
                    onSaved()
                }
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = mapError(result.error))
                    }
                }
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            when (val result = financeRepository.deleteTransaction(transactionId)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(statusMessage = "Transaksi dihapus.", errorMessage = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = mapError(result.error))
                }
            }
        }
    }

    fun exportCsv(outputStream: OutputStream) {
        val state = _uiState.value
        val categoryMap = state.categories.associate { it.id to it.name }
        viewModelScope.launch {
            try {
                val result = outputStream.use { stream ->
                    exportFinanceCsvUseCase.execute(
                        transactions = state.transactions,
                        categoryNamesById = categoryMap,
                        outputStream = stream
                    )
                }
                when (result) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(statusMessage = "Laporan CSV diekspor (${result.value} transaksi).")
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(errorMessage = mapError(result.error))
                    }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(errorMessage = "Gagal mengekspor laporan CSV.") }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    private fun parseIsoDateEpochMs(raw: String): Long? = runCatching {
        LocalDate.parse(raw.trim()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }.getOrNull()

    private fun mapError(error: VaultError): String = when (error) {
        is VaultError.InvalidInput -> error.reason
        is VaultError.VaultLocked -> "Vault terkunci."
        is VaultError.StorageUnavailable -> "Gagal menulis laporan ke penyimpanan."
        else -> "Gagal memproses transaksi keuangan."
    }

    class Factory(
        private val financeRepository: FinanceRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val saveFinanceTransactionUseCase: SaveFinanceTransactionUseCase,
        private val calculateFinanceSummaryUseCase: CalculateFinanceSummaryUseCase,
        private val exportFinanceCsvUseCase: ExportFinanceCsvUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FinanceTrackerViewModel(
                financeRepository = financeRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                saveFinanceTransactionUseCase = saveFinanceTransactionUseCase,
                calculateFinanceSummaryUseCase = calculateFinanceSummaryUseCase,
                exportFinanceCsvUseCase = exportFinanceCsvUseCase
            ) as T
        }
    }
}
