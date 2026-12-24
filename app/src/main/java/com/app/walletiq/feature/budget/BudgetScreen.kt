package com.app.walletiq.feature.budget

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.app.walletiq.*
import com.app.walletiq.core.designsystem.ScreenContent
import com.app.walletiq.core.designsystem.MonthSwitcher
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.feature.budget.components.BudgetCategoryList
import com.app.walletiq.feature.budget.components.budgetSections
import java.time.YearMonth

@Composable
internal fun BudgetScreen(
    insets: PaddingValues,
    month: YearMonth,
    categories: List<String>,
    budgets: Map<String, Long>,
    used: Map<String, Long>,
    threshold: Int,
    onMonthChange: (YearMonth) -> Unit,
    onSetBudget: (String) -> Unit
) {
    ScreenContent(insets) {
        MonthSwitcher(month, onMonthChange)
        PanelCard {
            SectionTitle(stringResource(R.string.ledger_category_budgets))
            Button(onClick = { onSetBudget(categories.firstOrNull().orEmpty()) }) { Text(stringResource(R.string.ledger_set_budget)) }
            val allNames = (categories + budgets.keys).distinct()
            val sections = budgetSections(allNames)
            BudgetCategoryList(sections, budgets, used, threshold)
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun BudgetScreenPreview() {
    val month = YearMonth.of(2026, 12)
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        BudgetScreen(
            insets = PaddingValues(),
            month = month,
            categories = listOf("Groceries", "Dining", "Transport", "Utilities", "Utilities › Electric", "Utilities › Gas"),
            budgets = mapOf("Groceries" to 45000L, "Dining" to 20000L, "Utilities › Electric" to 12000L, "Utilities › Gas" to 8000L),
            used = mapOf("Groceries" to 12580L, "Dining" to 17200L, "Utilities › Electric" to 11000L, "Utilities › Gas" to 7500L),
            threshold = 80,
            onMonthChange = {},
            onSetBudget = {}
        )
    }
}
