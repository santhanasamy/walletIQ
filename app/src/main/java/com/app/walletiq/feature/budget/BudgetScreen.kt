package com.app.walletiq.feature.budget

import androidx.compose.foundation.layout.PaddingValues
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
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
import com.app.walletiq.feature.categories.components.AddCategoryPills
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
    onEditBudget: (category: String, current: Long?) -> Unit,
    onAddCategory: () -> Unit,
    onAddSubcategory: () -> Unit,
    initiallyExpanded: Set<String> = emptySet()
) {
    ScreenContent(insets) {
        MonthSwitcher(month, onMonthChange)
        PanelCard {
            SectionTitle(stringResource(R.string.ledger_category_budgets))
            Text(
                stringResource(R.string.budget_monthly_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val allNames = (categories + budgets.keys).distinct()
            val sections = budgetSections(allNames)
            BudgetCategoryList(sections, budgets, used, threshold, onEditBudget, initiallyExpanded)
        }
        PanelCard {
            AddCategoryPills(onAddCategory, onAddSubcategory)
        }
    }
}

@Composable
private fun BudgetScreenSample(expanded: Set<String>) {
    BudgetScreen(
        insets = PaddingValues(),
        month = YearMonth.of(2026, 12),
        categories = listOf(
            "Groceries", "Housing", "Dining", "Utilities",
            "Utilities › Electric", "Utilities › Gas", "Utilities › Other"
        ),
        budgets = mapOf("Groceries" to 45000L, "Dining" to 20000L, "Utilities › Electric" to 12000L, "Utilities › Gas" to 8000L),
        used = mapOf("Groceries" to 12580L, "Dining" to 17200L, "Utilities" to 18500L, "Utilities › Electric" to 11000L, "Utilities › Gas" to 7500L),
        threshold = 80,
        onMonthChange = {},
        onEditBudget = { _, _ -> },
        onAddCategory = {},
        onAddSubcategory = {},
        initiallyExpanded = expanded
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 900, name = "Budget (collapsed)")
@Composable
private fun BudgetScreenPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) { BudgetScreenSample(emptySet()) }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1100, name = "Budget (Utilities expanded)")
@Composable
private fun BudgetScreenExpandedPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) { BudgetScreenSample(setOf("Utilities")) }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Budget (dark, expanded)")
@Composable
private fun BudgetScreenDarkPreview() {
    WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) { BudgetScreenSample(setOf("Utilities")) }
}
