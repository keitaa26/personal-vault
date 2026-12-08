package com.personalvault.app.feature.finance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.R
import com.personalvault.app.app.theme.VaultTheme
import com.personalvault.app.core.designsystem.LiquidFilterChip
import com.personalvault.app.core.designsystem.LiquidGlassCard
import com.personalvault.app.core.designsystem.LiquidGlassHeroCard
import com.personalvault.app.core.designsystem.LiquidGlassIconButton
import com.personalvault.app.core.designsystem.LiquidGlassScaffold
import com.personalvault.app.core.designsystem.LiquidPillButton
import com.personalvault.app.core.designsystem.LiquidStatusPill
import com.personalvault.app.core.designsystem.LiquidTextField
import com.personalvault.app.core.designsystem.LiquidTopBar
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.CurrencySummary
import com.personalvault.app.domain.model.FinancePeriodFilter
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import com.personalvault.app.domain.model.MoneyFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
fun FinanceTrackerScreen(
    viewModel: FinanceTrackerViewModel,
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val glass = VaultTheme.glass
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val categoryNames = uiState.categories.associate { it.id to it.name }

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<FinanceTransaction?>(null) }
    var deletingTx by remember { mutableStateOf<FinanceTransaction?>(null) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val stream = context.contentResolver.openOutputStream(uri)
            if (stream != null) {
                viewModel.exportCsv(stream)
            }
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    LiquidGlassScaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LiquidTopBar(
                title = stringResource(R.string.finance_title),
                onBack = onBack,
                actions = {
                    LiquidGlassIconButton(
                        icon = Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.finance_cd_export_csv),
                        enabled = uiState.transactions.isNotEmpty(),
                        onClick = { exportCsvLauncher.launch("personal-vault-finance.csv") }
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Outlined.Category,
                        contentDescription = stringResource(R.string.finance_cd_categories),
                        onClick = onOpenCategories
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTx = null
                    viewModel.clearMessages()
                    showEditorDialog = true
                },
                shape = CircleShape,
                containerColor = glass.accent,
                contentColor = Color.White
            ) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.finance_cd_add))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.finance_manual_notice),
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinancePeriodFilter.entries.forEach { period ->
                    LiquidFilterChip(
                        selected = uiState.periodFilter == period,
                        label = period.displayLabel,
                        onClick = { viewModel.onPeriodSelected(period) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidFilterChip(
                    selected = uiState.selectedType == null,
                    label = stringResource(R.string.finance_filter_all_types),
                    onClick = { viewModel.onTypeSelected(null) }
                )
                FinanceTransactionType.entries.forEach { type ->
                    LiquidFilterChip(
                        selected = uiState.selectedType == type,
                        label = type.displayLabel,
                        onClick = { viewModel.onTypeSelected(type) }
                    )
                }
                uiState.categories.forEach { category ->
                    LiquidFilterChip(
                        selected = uiState.selectedCategoryId == category.id,
                        label = category.name,
                        onClick = { viewModel.onCategorySelected(category.id) }
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = error,
                    color = glass.coral,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = glass.accent)
                    }
                }
                uiState.transactions.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.finance_empty_filtered),
                                style = MaterialTheme.typography.bodyLarge,
                                color = glass.textSecondary
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.summariesByCurrency, key = { "summary_${it.currencyCode}" }) { summary ->
                            CurrencySummaryCard(summary = summary)
                        }
                        items(uiState.transactions, key = { it.id }) { tx ->
                            FinanceTransactionCard(
                                transaction = tx,
                                categoryName = tx.categoryId?.let { categoryNames[it] },
                                onEdit = {
                                    editingTx = tx
                                    viewModel.clearMessages()
                                    showEditorDialog = true
                                },
                                onDelete = { deletingTx = tx }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        FinanceTransactionEditorDialog(
            initial = editingTx,
            categories = uiState.categories,
            isSaving = uiState.isSaving,
            errorMessage = uiState.errorMessage,
            onDismiss = {
                showEditorDialog = false
                editingTx = null
                viewModel.clearMessages()
            },
            onSave = { categoryId, type, rawAmount, currency, dateIso, desc, notes ->
                viewModel.saveTransaction(
                    transactionId = editingTx?.id,
                    categoryId = categoryId,
                    type = type,
                    rawAmount = rawAmount,
                    currencyCode = currency,
                    dateIso = dateIso,
                    description = desc,
                    notes = notes,
                    onSaved = {
                        showEditorDialog = false
                        editingTx = null
                    }
                )
            }
        )
    }

    deletingTx?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTx = null },
            containerColor = glass.glassSurfaceBottom,
            titleContentColor = glass.textPrimary,
            textContentColor = glass.textSecondary,
            shape = RoundedCornerShape(16.dp),
            title = { Text(stringResource(R.string.finance_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.finance_delete_message,
                        MoneyFormatter.formatMinorUnits(target.amountMinor, target.currencyCode)
                    )
                )
            },
            confirmButton = {
                LiquidPillButton(
                    text = stringResource(R.string.common_delete),
                    onClick = {
                        deletingTx = null
                        viewModel.deleteTransaction(target.id)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingTx = null }) {
                    Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun CurrencySummaryCard(summary: CurrencySummary) {
    val glass = VaultTheme.glass
    LiquidGlassHeroCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.finance_summary_header),
                style = MaterialTheme.typography.labelSmall,
                color = glass.textSecondary
            )
            LiquidStatusPill(
                text = stringResource(R.string.finance_summary_badge, summary.currencyCode, summary.transactionCount),
                color = glass.accent
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = MoneyFormatter.formatMinorUnits(summary.netBalanceMinor, summary.currencyCode),
            style = MaterialTheme.typography.displaySmall,
            color = glass.textPrimary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    stringResource(R.string.finance_income_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary
                )
                Text(
                    text = MoneyFormatter.formatMinorUnits(summary.totalIncomeMinor, summary.currencyCode),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.emerald
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    stringResource(R.string.finance_expense_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary
                )
                Text(
                    text = MoneyFormatter.formatMinorUnits(summary.totalExpenseMinor, summary.currencyCode),
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.coral
                )
            }
        }

        val totalFlow = summary.totalIncomeMinor + summary.totalExpenseMinor
        if (totalFlow > 0L) {
            Spacer(modifier = Modifier.height(10.dp))
            val incomeRatio = (summary.totalIncomeMinor.toFloat() / totalFlow.toFloat()).coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            ) {
                if (incomeRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(incomeRatio)
                            .height(8.dp)
                            .background(glass.emerald)
                    )
                }
                val expenseRatio = 1f - incomeRatio
                if (expenseRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(expenseRatio)
                            .height(8.dp)
                            .background(glass.coral)
                    )
                }
            }
        }
    }
}

@Composable
private fun FinanceTransactionCard(
    transaction: FinanceTransaction,
    categoryName: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val glass = VaultTheme.glass
    val dateLabel = DateTimeFormatter.ISO_LOCAL_DATE
        .withZone(ZoneOffset.UTC)
        .format(Instant.ofEpochMilli(transaction.transactionDateEpochMs))
    val formatted = MoneyFormatter.formatMinorUnits(transaction.amountMinor, transaction.currencyCode)
    val prefix = if (transaction.type == FinanceTransactionType.INCOME) "+" else "-"
    val amountColor = if (transaction.type == FinanceTransactionType.INCOME) glass.emerald else glass.coral

    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$prefix$formatted",
                    style = MaterialTheme.typography.titleMedium,
                    color = amountColor
                )
                Text(
                    text = buildString {
                        append(dateLabel)
                        if (categoryName != null) {
                            append(" • ")
                            append(categoryName)
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textSecondary
                )
                transaction.description?.let { desc ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textPrimary
                    )
                }
                transaction.notes?.let { notes ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.common_notes_prefix, notes),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidGlassIconButton(
                    icon = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.common_edit),
                    onClick = onEdit
                )
                LiquidGlassIconButton(
                    icon = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.common_delete),
                    tint = glass.coral,
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun FinanceTransactionEditorDialog(
    initial: FinanceTransaction?,
    categories: List<Category>,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String?, FinanceTransactionType, String, String, String, String?, String?) -> Unit
) {
    val glass = VaultTheme.glass
    var type by remember(initial) { mutableStateOf(initial?.type ?: FinanceTransactionType.EXPENSE) }
    var currency by remember(initial) { mutableStateOf(initial?.currencyCode ?: "IDR") }
    var amountInput by remember(initial) {
        mutableStateOf(
            initial?.let { MoneyFormatter.formatInputValue(it.amountMinor, it.currencyCode) }.orEmpty()
        )
    }
    var dateIso by remember(initial) {
        val defaultDate = initial?.let {
            DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC)
                .format(Instant.ofEpochMilli(it.transactionDateEpochMs))
        } ?: LocalDate.now(ZoneOffset.UTC).toString()
        mutableStateOf(defaultDate)
    }
    var selectedCategoryId by remember(initial) { mutableStateOf(initial?.categoryId) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = glass.glassSurfaceBottom,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                if (initial == null) {
                    stringResource(R.string.finance_editor_add_title)
                } else {
                    stringResource(R.string.finance_editor_edit_title)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FinanceTransactionType.entries.forEach { option ->
                        LiquidFilterChip(
                            selected = type == option,
                            label = option.displayLabel,
                            onClick = { type = option }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MoneyFormatter.SUPPORTED_CURRENCIES.forEach { code ->
                        LiquidFilterChip(
                            selected = currency == code,
                            label = code,
                            onClick = { currency = code }
                        )
                    }
                }
                LiquidTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = if (MoneyFormatter.fractionDigits(currency) == 0) {
                        stringResource(R.string.finance_editor_amount_integer_label, currency)
                    } else {
                        stringResource(R.string.finance_editor_amount_decimal_label, currency)
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                LiquidTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = stringResource(R.string.finance_editor_date_label),
                    modifier = Modifier.fillMaxWidth()
                )
                if (categories.isNotEmpty()) {
                    Text(
                        stringResource(R.string.common_category),
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.textSecondary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiquidFilterChip(
                            selected = selectedCategoryId == null,
                            label = stringResource(R.string.common_uncategorized),
                            onClick = { selectedCategoryId = null }
                        )
                        categories.forEach { cat ->
                            LiquidFilterChip(
                                selected = selectedCategoryId == cat.id,
                                label = cat.name,
                                onClick = { selectedCategoryId = cat.id }
                            )
                        }
                    }
                }
                LiquidTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = stringResource(R.string.finance_editor_description_label),
                    modifier = Modifier.fillMaxWidth()
                )
                LiquidTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = stringResource(R.string.finance_editor_notes_label),
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = glass.coral,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            LiquidPillButton(
                text = stringResource(R.string.common_save),
                enabled = !isSaving,
                onClick = {
                    onSave(selectedCategoryId, type, amountInput, currency, dateIso, description, notes)
                }
            )
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = glass.textSecondary)
            }
        }
    )
}
