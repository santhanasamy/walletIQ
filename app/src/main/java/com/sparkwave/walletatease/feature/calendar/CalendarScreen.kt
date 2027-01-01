package com.sparkwave.walletatease.feature.calendar

import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.ui.components.EmptyState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.feature.calendar.components.CalendarMonth
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.MonthSwitcher
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.ui.components.TransactionRow
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun CalendarScreen(
    insets: PaddingValues,
    month: YearMonth,
    selectedDay: String,
    dayTotals: Map<String, Long>,
    daily: Map<String, List<Entry>>,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onAddForDay: (String) -> Unit,
    onPreview: (Entry) -> Unit,
    onEdit: (Entry) -> Unit,
    onDelete: (Entry) -> Unit
) {
    var collapsed by rememberSaveable { mutableStateOf(false) }
    ScreenContent(insets) {
        MonthSwitcher(month, onMonthChange, trailing = {
            IconButton(onClick = { collapsed = !collapsed }) {
                AppIcon(
                    AppGlyph.Next,
                    Modifier.rotate(if (collapsed) 90f else -90f),
                    description = stringResource(if (collapsed) R.string.calendar_expand else R.string.calendar_collapse)
                )
            }
        })
        val day = LocalDate.parse(selectedDay).takeIf { YearMonth.from(it) == month } ?: month.atDay(1)
        PanelCard { CalendarMonth(month, dayTotals, day, collapsed) { onSelectDay(it) } }
        PanelCard {
            SectionTitle(day.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())))
            val dailyEntries = daily[day.toString()].orEmpty()
            if (dailyEntries.isEmpty()) EmptyState(
                glyph = AppGlyph.Calendar,
                title = stringResource(R.string.ledger_no_transactions_for_date),
                message = stringResource(R.string.ledger_no_transactions_for_date_hint)
            )
            dailyEntries.forEach { item ->
                TransactionRow(item, onClick = { onPreview(item) }, onEdit = { onEdit(item) }, onDelete = { onDelete(item) })
            }
            Button(
                onClick = { onAddForDay(day.toString()) },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) { Text(stringResource(R.string.ledger_add_expense_date)) }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun CalendarScreenPreview() {
    val month = YearMonth.of(2026, 12)
    val entries = listOf(
        Entry("00000000-0000-0000-0000-000000000001", 12580, "Groceries", "Weekly shop", month.atDay(8).toString(), false),
        Entry("00000000-0000-0000-0000-000000000002", 3875, "Eat Out", "Dinner", month.atDay(8).toString(), false)
    )
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        CalendarScreen(
            insets = PaddingValues(),
            month = month,
            selectedDay = month.atDay(8).toString(),
            dayTotals = mapOf(month.atDay(8).toString() to 16455L),
            daily = mapOf(month.atDay(8).toString() to entries),
            onMonthChange = {},
            onSelectDay = {},
            onAddForDay = {},
            onPreview = {},
            onEdit = {},
            onDelete = {}
        )
    }
}
