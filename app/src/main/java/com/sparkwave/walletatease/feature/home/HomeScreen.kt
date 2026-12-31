package com.sparkwave.walletatease.feature.home

import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.EmptyState
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.Entry
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.MonthSwitcher
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.ui.components.TransactionRow
import com.sparkwave.walletatease.core.ui.components.BudgetGroupRow
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.core.model.budgetGroups
import com.sparkwave.walletatease.core.model.budgetSpending
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.feature.categories.orderedCategories
import com.sparkwave.walletatease.feature.home.components.HomeGreeting
import com.sparkwave.walletatease.feature.home.components.HomeQuickActions
import com.sparkwave.walletatease.feature.home.components.MonthlyBalance
import com.sparkwave.walletatease.feature.home.components.SpendingDonut
import com.sparkwave.walletatease.feature.main.MainScaffold
import java.time.LocalDate
import java.time.YearMonth

@Composable
internal fun HomeScreen(
    insets: PaddingValues,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    entries: List<Entry>,
    categories: List<String>,
    budgets: Map<String, Long>,
    spending: Map<String, Long>,
    forecast: @Composable () -> Unit,
    onDay: (LocalDate) -> Unit,
    total: Long, income: Long, limits: Long, used: Map<String, Long>,
    previousSpending: Long = 0,
    threshold: Int = 80,
    onExpense: () -> Unit = {},
    onIncome: () -> Unit = {},
    onViewAll: () -> Unit = {},
    onReports: () -> Unit = {},
    onBudgets: () -> Unit = {},
    onPreviewTransaction: (Entry) -> Unit = {},
    inviteBanner: @Composable () -> Unit = {}
) {
    ScreenContent(insets) {
        HomeGreeting()
        inviteBanner()
        MonthSwitcher(month, onMonthChange)
        MonthlyBalance(total, income, limits, previousSpending)
        HomeQuickActions(onExpense, onIncome, onReports, onBudgets)
        PanelCard {
            SectionTitle(stringResource(R.string.ledger_spending_overview))
            Text(dollars(total), style = MaterialTheme.typography.headlineSmall)
            SpendingDonut(spending)
        }
        PanelCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle(stringResource(R.string.ledger_recent_transactions)) }
                TextButton(onClick = onViewAll) { Text(stringResource(R.string.ledger_view_all)) }
            }
            if (entries.isEmpty()) EmptyState(
                glyph = AppGlyph.History,
                title = stringResource(R.string.ledger_no_transactions),
                message = stringResource(R.string.ledger_no_transactions_hint)
            )
            entries.take(4).forEachIndexed { index, entry ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TransactionRow(entry, onClick = { onPreviewTransaction(entry) })
            }
        }
        PanelCard {
            SectionTitle(stringResource(R.string.ledger_budget_progress))
            if (budgets.isEmpty()) {
                EmptyState(
                    glyph = AppGlyph.Budget,
                    title = stringResource(R.string.ledger_no_budgets_title),
                    message = stringResource(R.string.ledger_set_budget_prompt)
                )
            } else {
                val remappedSpending = budgetSpending(spending, categories)
                val groups = budgetGroups(budgets, remappedSpending, orderedCategories(categories), 1)
                // Hide parents with no child budgets (limit == 0)
                groups.filter { it.limit > 0 }.forEachIndexed { index, group ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    BudgetGroupRow(group = group, threshold = threshold)
                }
            }
            TextButton(onClick = onBudgets) { Text(stringResource(R.string.ledger_manage_budgets)) }
        }
        forecast()
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_NO, name = "Home")
@Preview(showBackground = true, widthDp = 800, heightDp = 1024, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Home tablet")
@Composable
private fun HomeScreenPreview() {
    val month = YearMonth.now()
    val entries = listOf(
        Entry("00000000-0000-0000-0000-000000000001", 12580, "Groceries", "Weekly shop", month.atDay(8).toString(), false),
        Entry("00000000-0000-0000-0000-000000000002", 3875, "Eat Out", "Dinner", month.atDay(6).toString(), false),
        Entry("00000000-0000-0000-0000-000000000003", 240000, "Income", "Paycheck", month.atDay(1).toString(), true)
    )
    WalletAtEaseTheme(dark = androidx.compose.foundation.isSystemInDarkTheme(), palette = ExpensePalette.Emerald) {
        MainScaffold(tab = 0, onTabChange = {}, onAdd = {}) { _, insets ->
            HomeScreen(insets, month, {}, entries, defaultCategories, mapOf("Groceries" to 45000L),
                mapOf("Groceries" to 12580L, "Eat Out" to 3875L),
                used = mapOf("Groceries" to 12580L), total = 16455L, income = 240000L, limits = 45000L, forecast = {},
                onDay = {}
            )
        }
    }
}
