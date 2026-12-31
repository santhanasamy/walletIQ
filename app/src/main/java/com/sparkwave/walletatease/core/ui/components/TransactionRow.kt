package com.sparkwave.walletatease.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.feature.categories.components.CategoryMark
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.Entry
import com.sparkwave.walletatease.core.ui.signedMoney
import com.sparkwave.walletatease.dollars
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.integerResource

@Composable
internal fun TransactionRow(
    entry: Entry,
    onClick: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    tripSplitSummary: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val incomeLabel = stringResource(R.string.ledger_income)
    val isKnownIncomeType = entry.income && entry.category.isNotBlank() && categoryCatalog.incomeTypes.contains(entry.category)
    val title = if (entry.income) {
        if (isKnownIncomeType) entry.category else incomeLabel
    } else entry.category
    val date = LocalDate.parse(entry.date).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
    val separator = stringResource(R.string.common_separator)
    val baseParts = listOf(date, entry.description, entry.note).filter(String::isNotBlank)
    val allParts = if (tripSplitSummary != null) baseParts + tripSplitSummary else baseParts
    val detail = allParts.joinToString(separator)
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (entry.income) {
            if (isKnownIncomeType) {
                CategoryMark(entry.category)
            } else {
                Surface(shape = RoundedCornerShape(11.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { AppIcon(AppGlyph.Inflow) }
                }
            }
        } else CategoryMark(entry.category)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = integerResource(R.integer.limit_lines_summary),
                overflow = TextOverflow.Ellipsis
            )
        }
        val amount = signedMoney(entry.cents, entry.income)
        Text(
            amount,
            Modifier.widthIn(max = 138.dp),
            color = if (entry.income) colors.secondary else colors.onSurface,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            softWrap = false
        )
        if (onEdit != null && onDelete != null) {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    AppIcon(AppGlyph.Options, description = stringResource(R.string.ledger_transaction_options, title))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.common_edit)) }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.common_delete), color = colors.error) }, onClick = { menuOpen = false; onDelete() })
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
    Entry("00000000-0000-0000-0000-000000000004", 240000, "Salary", "Paycheck", previewMonth.atDay(1).toString(), true),
    Entry("00000000-0000-0000-0000-000000000005", 50000, "Bonus", "Year-end", previewMonth.atDay(15).toString(), true)
)

@Preview(showBackground = true, widthDp = 390, name = "Transaction rows")
@Composable
private fun TransactionRowPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TransactionRow(previewEntries[0])
            TransactionRow(previewEntries[1], onEdit = {}, onDelete = {})
            TransactionRow(previewEntries[3], onEdit = {}, onDelete = {})
            TransactionRow(previewEntries[4], onEdit = {}, onDelete = {})
        }
    }
}
