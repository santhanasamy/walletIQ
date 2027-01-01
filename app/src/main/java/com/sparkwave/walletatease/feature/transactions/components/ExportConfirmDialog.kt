package com.sparkwave.walletatease.feature.transactions.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.expenseMoney
import com.sparkwave.walletatease.feature.transactions.ExportSummary
import java.math.BigDecimal

/** Confirms a Transactions CSV export: the range, the search (if any), the row count and the totals. */
@Composable
internal fun ExportConfirmDialog(rangeText: String, search: String, summary: ExportSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ledger_export_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.ledger_export_confirm_range, rangeText))
                if (search.isNotBlank()) Text(stringResource(R.string.ledger_export_confirm_search, search.trim()))
                Text(pluralStringResource(R.plurals.ledger_export_confirm_count, summary.count, summary.count))
                Text(stringResource(R.string.ledger_export_confirm_income, expenseMoney(BigDecimal.valueOf(summary.income))))
                Text(stringResource(R.string.ledger_export_confirm_expenses, expenseMoney(BigDecimal.valueOf(summary.expenses))))
            }
        },
        confirmButton = { Button(onClick = onConfirm) { Text(stringResource(R.string.ledger_export_confirm_action)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Preview(showBackground = true, widthDp = 390, name = "Export confirm")
@Composable
private fun ExportConfirmDialogPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        ExportConfirmDialog(
            rangeText = "This Month (12/01/2026 – 12/31/2026)",
            search = "coffee",
            summary = ExportSummary(count = 12, income = 240000, expenses = 48230),
            onConfirm = {}, onDismiss = {}
        )
    }
}
