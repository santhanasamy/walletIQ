package com.sparkwave.walletatease.feature.transactions.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.transactions.TxFilter
import com.sparkwave.walletatease.feature.transactions.TxRange
import com.sparkwave.walletatease.feature.transactions.rangeLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** The chip text for [filter]'s range; a custom range with both dates shows the dates instead. */
@Composable
internal fun txRangeChipLabel(filter: TxFilter): String = when (filter.range) {
    TxRange.THIS_MONTH -> stringResource(R.string.ledger_filter_this_month)
    TxRange.PREVIOUS_MONTH -> stringResource(R.string.ledger_filter_previous_month)
    TxRange.ALL_TIME -> stringResource(R.string.ledger_filter_all_time)
    TxRange.CUSTOM -> if (filter.from != null && filter.to != null) rangeLabel(filter.from, filter.to, Locale.getDefault())
        else stringResource(R.string.ledger_filter_custom)
}

/** This Month, Previous Month, All Time and Custom Range chips; Custom always opens the range picker. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionFilterChips(filter: TxFilter, onFilterChange: (TxFilter) -> Unit, today: LocalDate) {
    var picking by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(TxRange.THIS_MONTH, TxRange.PREVIOUS_MONTH, TxRange.ALL_TIME).forEach { range ->
            FilterChip(filter.range == range, { onFilterChange(TxFilter(range)) }, { Text(txRangeChipLabel(TxFilter(range))) })
        }
        FilterChip(filter.range == TxRange.CUSTOM, { picking = true }, {
            Text(if (filter.range == TxRange.CUSTOM) txRangeChipLabel(filter) else stringResource(R.string.ledger_filter_custom))
        })
    }
    if (picking) {
        TxRangePickerDialog(
            initial = filter.takeIf { it.range == TxRange.CUSTOM },
            today = today,
            onDismiss = { picking = false },
            onPicked = { from, to ->
                picking = false
                onFilterChange(TxFilter(TxRange.CUSTOM, from, to))
            }
        )
    }
}

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TxRangePickerDialog(initial: TxFilter?, today: LocalDate, onDismiss: () -> Unit, onPicked: (LocalDate, LocalDate) -> Unit) {
    // The Material date picker works in UTC milliseconds at midnight; nothing after today can be picked.
    val latest = today.utcMillis()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.from?.utcMillis(),
        initialSelectedEndDateMillis = initial?.to?.utcMillis(),
        yearRange = 1900..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= latest
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    )
    val start = state.selectedStartDateMillis
    val end = state.selectedEndDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = start != null && end != null,
                onClick = { if (start != null && end != null) onPicked(start.utcDate(), end.utcDate()) }
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    ) {
        DateRangePicker(state = state, modifier = Modifier.height(500.dp))
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Filter chips - this month")
@Composable
private fun TransactionFilterChipsPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TransactionFilterChips(TxFilter(), onFilterChange = {}, today = LocalDate.of(2026, 12, 26))
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Filter chips - custom range")
@Composable
private fun TransactionFilterChipsCustomPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TransactionFilterChips(
            TxFilter(TxRange.CUSTOM, LocalDate.of(2026, 6, 15), LocalDate.of(2026, 12, 31)),
            onFilterChange = {}, today = LocalDate.of(2026, 12, 26)
        )
    }
}
