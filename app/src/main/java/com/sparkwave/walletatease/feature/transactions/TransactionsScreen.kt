package com.sparkwave.walletatease.feature.transactions

import com.sparkwave.walletatease.core.ui.components.EmptyStateSize
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.EmptyState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.Entry
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.ledgerContentPadding
import com.sparkwave.walletatease.core.ui.components.TransactionRow
import com.sparkwave.walletatease.feature.transactions.components.TransactionFilterChips
import java.time.LocalDate
import java.time.YearMonth

@Composable
internal fun TransactionsScreen(
    insets: PaddingValues,
    entries: List<Entry>,
    search: String, onSearch: (String) -> Unit,
    filter: TxFilter, onFilterChange: (TxFilter) -> Unit, exportEnabled: Boolean,
    today: LocalDate,
    onExport: () -> Unit,
    onPreview: (Entry) -> Unit,
    onEdit: (Entry) -> Unit,
    onDelete: (Entry) -> Unit,
    splitSummary: (Entry) -> String? = { null }
) {

    val matches = entries
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ledgerContentPadding(insets, topSpacing = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.ledger_transactions_title))
                OutlinedTextField(
                    search, { onSearch(it) },
                    label = { Text(stringResource(R.string.ledger_search_transactions)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                TransactionFilterChips(filter, onFilterChange, today)
                TextButton(onClick = onExport, enabled = exportEnabled) { Text(stringResource(R.string.ledger_export_csv)) }
            }
        }
        if (matches.isEmpty()) {
            item {
                val searching = search.isNotBlank()
                val ranged = !searching && filter.range != TxRange.ALL_TIME
                EmptyState(
                    glyph = if (searching) AppGlyph.Search else AppGlyph.History,
                    title = stringResource(when {
                        ranged -> R.string.ledger_no_transactions_in_range
                        searching -> R.string.ledger_no_matching
                        else -> R.string.ledger_no_transactions_yet
                    }),
                    message = stringResource(when {
                        ranged -> R.string.ledger_no_transactions_in_range_hint
                        searching -> R.string.ledger_no_matching_hint
                        else -> R.string.ledger_no_transactions_yet_hint
                    }),
                    size = EmptyStateSize.Page
                )
            }
        }
        items(matches, key = { it.id }) { entry ->
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(Modifier.padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)) {
                    TransactionRow(entry, onClick = { onPreview(entry) }, onEdit = { onEdit(entry) }, onDelete = { onDelete(entry) }, tripSplitSummary = splitSummary(entry))
                }
            }
        }
    }
}

private val previewMonth: YearMonth = YearMonth.of(2026, 12)

private val previewEntries = listOf(
    Entry("00000000-0000-0000-0000-000000000001", 12580, "Groceries", "Weekly shop", previewMonth.atDay(8).toString(), false),
    Entry("00000000-0000-0000-0000-000000000002", 3875, "Eat Out", "Dinner", previewMonth.atDay(6).toString(), false, description = "Bistro"),
    Entry("00000000-0000-0000-0000-000000000003", 6420, "Transport", "", previewMonth.atDay(4).toString(), false, description = "Fuel"),
    Entry("00000000-0000-0000-0000-000000000004", 240000, "Income", "Paycheck", previewMonth.atDay(1).toString(), true)
)

@Preview(showBackground = true, widthDp = 390, heightDp = 700, name = "Transactions")
@Composable
private fun TransactionsScreenPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TransactionsScreen(PaddingValues(0.dp), previewEntries, search = "", onSearch = {},
            filter = TxFilter(), onFilterChange = {}, exportEnabled = true, today = previewMonth.atDay(26), onExport = {}, onPreview = {}, onEdit = {}, onDelete = {})
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Transactions empty search")
@Composable
private fun TransactionsScreenEmptyPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TransactionsScreen(PaddingValues(0.dp), emptyList(), search = "coffee", onSearch = {},
            filter = TxFilter(), onFilterChange = {}, exportEnabled = false, today = previewMonth.atDay(26), onExport = {}, onPreview = {}, onEdit = {}, onDelete = {})
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Transactions empty range")
@Composable
private fun TransactionsScreenEmptyRangePreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TransactionsScreen(PaddingValues(0.dp), emptyList(), search = "", onSearch = {},
            filter = TxFilter(TxRange.PREVIOUS_MONTH), onFilterChange = {}, exportEnabled = false, today = previewMonth.atDay(26),
            onExport = {}, onPreview = {}, onEdit = {}, onDelete = {})
    }
}
