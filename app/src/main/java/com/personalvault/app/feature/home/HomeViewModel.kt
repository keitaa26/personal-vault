package com.personalvault.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import com.personalvault.app.domain.model.MoneyFormatter
import com.personalvault.app.domain.repository.DocumentRepository
import com.personalvault.app.domain.repository.FinanceRepository
import com.personalvault.app.domain.repository.PasswordRepository
import com.personalvault.app.domain.repository.PreferencesRepository
import com.personalvault.app.domain.repository.PrivateNoteRepository
import com.personalvault.app.domain.repository.TutorialLinkRepository
import com.personalvault.app.domain.usecase.vault.LockVaultUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

enum class HomeRecentModule {
    PASSWORD,
    FINANCE,
    NOTE,
    DOCUMENT
}

data class HomeRecentItem(
    val id: String,
    val title: String?,
    val subtitle: String?,
    val module: HomeRecentModule,
    val fallbackTypeLabel: String? = null,
    val updatedAtMs: Long
)

data class HomeUiState(
    val appLockEnabled: Boolean = false,
    val passwordCount: Int = 0,
    val noteCount: Int = 0,
    val documentCount: Int = 0,
    val linkCount: Int = 0,
    val transactionCount: Int = 0,
    val totalItemCount: Int = 0,
    val primaryBalanceFormatted: String? = null,
    val primaryCurrencyCode: String? = null,
    val recentItems: List<HomeRecentItem> = emptyList()
)

private data class VaultAggregateSnapshot(
    val passwordCount: Int,
    val noteCount: Int,
    val documentCount: Int,
    val linkCount: Int,
    val transactionCount: Int,
    val totalItemCount: Int,
    val primaryBalanceFormatted: String?,
    val primaryCurrencyCode: String?,
    val recentItems: List<HomeRecentItem>
)

/**
 * Coordinates live ADOM/Vaulta-inspired home dashboard metrics, recent encrypted items, and manual app lock.
 */
class HomeViewModel(
    private val lockVaultUseCase: LockVaultUseCase,
    private val preferencesRepository: PreferencesRepository,
    private val passwordRepository: PasswordRepository,
    private val financeRepository: FinanceRepository,
    private val privateNoteRepository: PrivateNoteRepository,
    private val documentRepository: DocumentRepository,
    private val tutorialLinkRepository: TutorialLinkRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val aggregateFlow = combine(
                passwordRepository.observeSummaries().catch { emit(emptyList()) },
                financeRepository.observeTransactions().catch { emit(emptyList()) },
                privateNoteRepository.observeNotes().catch { emit(emptyList()) },
                documentRepository.observeDocuments().catch { emit(emptyList()) },
                tutorialLinkRepository.observeLinks().catch { emit(emptyList()) }
            ) { passwords, transactions, notes, documents, links ->
                val (balanceText, currencyCode) = computePrimaryBalance(transactions)

                val recent = buildList {
                    passwords.forEach { p ->
                        add(
                            HomeRecentItem(
                                id = p.id,
                                title = p.serviceName,
                                subtitle = p.username?.takeIf { it.isNotBlank() },
                                module = HomeRecentModule.PASSWORD,
                                updatedAtMs = p.updatedAt
                            )
                        )
                    }
                    notes.forEach { n ->
                        add(
                            HomeRecentItem(
                                id = n.id,
                                title = n.title,
                                subtitle = null,
                                module = HomeRecentModule.NOTE,
                                updatedAtMs = n.updatedAt
                            )
                        )
                    }
                    transactions.forEach { tx ->
                        val sign = if (tx.type == FinanceTransactionType.INCOME) "+" else "-"
                        add(
                            HomeRecentItem(
                                id = tx.id,
                                title = tx.description?.takeIf { it.isNotBlank() },
                                subtitle = "$sign${MoneyFormatter.formatMinorUnits(tx.amountMinor, tx.currencyCode)}",
                                module = HomeRecentModule.FINANCE,
                                fallbackTypeLabel = tx.type.displayLabel,
                                updatedAtMs = tx.updatedAt
                            )
                        )
                    }
                    documents.forEach { d ->
                        add(
                            HomeRecentItem(
                                id = d.id,
                                title = d.displayName,
                                subtitle = d.previewType.displayLabel,
                                module = HomeRecentModule.DOCUMENT,
                                updatedAtMs = d.updatedAt
                            )
                        )
                    }
                }
                    .sortedByDescending { it.updatedAtMs }
                    .take(MAX_RECENT_ITEMS)

                VaultAggregateSnapshot(
                    passwordCount = passwords.size,
                    noteCount = notes.size,
                    documentCount = documents.size,
                    linkCount = links.size,
                    transactionCount = transactions.size,
                    totalItemCount = passwords.size + notes.size + documents.size + links.size + transactions.size,
                    primaryBalanceFormatted = balanceText,
                    primaryCurrencyCode = currencyCode,
                    recentItems = recent
                )
            }

            combine(
                preferencesRepository.preferences,
                aggregateFlow
            ) { prefs, snapshot ->
                HomeUiState(
                    appLockEnabled = prefs.appLockEnabled,
                    passwordCount = snapshot.passwordCount,
                    noteCount = snapshot.noteCount,
                    documentCount = snapshot.documentCount,
                    linkCount = snapshot.linkCount,
                    transactionCount = snapshot.transactionCount,
                    totalItemCount = snapshot.totalItemCount,
                    primaryBalanceFormatted = snapshot.primaryBalanceFormatted,
                    primaryCurrencyCode = snapshot.primaryCurrencyCode,
                    recentItems = snapshot.recentItems
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun lockVault() {
        lockVaultUseCase.execute()
    }

    private fun computePrimaryBalance(transactions: List<FinanceTransaction>): Pair<String?, String?> {
        if (transactions.isEmpty()) return null to null
        val byCurrency = transactions.groupBy { it.currencyCode }
        val primaryCurrency = if (byCurrency.containsKey("IDR")) {
            "IDR"
        } else {
            byCurrency.maxByOrNull { it.value.size }?.key ?: transactions.first().currencyCode
        }
        val scoped = byCurrency[primaryCurrency].orEmpty()
        var netMinor = 0L
        for (tx in scoped) {
            netMinor += if (tx.type == FinanceTransactionType.INCOME) tx.amountMinor else -tx.amountMinor
        }
        return MoneyFormatter.formatMinorUnits(netMinor, primaryCurrency) to primaryCurrency
    }

    companion object {
        private const val MAX_RECENT_ITEMS = 5
    }

    class Factory(
        private val lockVaultUseCase: LockVaultUseCase,
        private val preferencesRepository: PreferencesRepository,
        private val passwordRepository: PasswordRepository,
        private val financeRepository: FinanceRepository,
        private val privateNoteRepository: PrivateNoteRepository,
        private val documentRepository: DocumentRepository,
        private val tutorialLinkRepository: TutorialLinkRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                lockVaultUseCase = lockVaultUseCase,
                preferencesRepository = preferencesRepository,
                passwordRepository = passwordRepository,
                financeRepository = financeRepository,
                privateNoteRepository = privateNoteRepository,
                documentRepository = documentRepository,
                tutorialLinkRepository = tutorialLinkRepository
            ) as T
        }
    }
}
