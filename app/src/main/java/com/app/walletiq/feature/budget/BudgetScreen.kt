package com.app.walletiq.feature.budget

import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.ui.components.EmptyState
import androidx.compose.foundation.layout.PaddingValues
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.*
import com.app.walletiq.core.designsystem.ScreenContent
import com.app.walletiq.core.designsystem.MonthSwitcher
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.feature.budget.components.BudgetCategoryList
import com.app.walletiq.feature.categories.components.filterCategories
import com.app.walletiq.feature.categories.components.CategoryActionChips
import com.app.walletiq.feature.categories.orderedCategories
import com.app.walletiq.feature.settings.categories.components.ReorderableCategoryList
import java.time.YearMonth

@Composable
internal fun BudgetScreen(
    insets: PaddingValues,
    month: YearMonth,
    categories: List<String>,
    categoryIcons: Map<String, String>,
    budgets: Map<String, Long>,
    spending: Map<String, Long>,
    threshold: Int,
    onMonthChange: (YearMonth) -> Unit,
    onEditBudget: (category: String, current: Long?) -> Unit,
    onAddCategory: () -> Unit,
    onAddSubcategory: () -> Unit,
    onReorder: (List<String>, Int, Int) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var reorderMode by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    ScreenContent(insets) {
        MonthSwitcher(month, onMonthChange)
        CategoryActionChips(
            onReorder = if (!reorderMode) {{ reorderMode = true }} else null,
            onAddCategory = onAddCategory,
            onAddSubcategory = onAddSubcategory,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            reorderMode = reorderMode,
            onReorderDone = { reorderMode = false },
            searchExpanded = searchExpanded,
            onSearchExpandedChange = { searchExpanded = it }
        )
        PanelCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(stringResource(R.string.ledger_category_budgets))
                Text(
                    stringResource(R.string.budget_monthly_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (reorderMode) {
                    val ordered = orderedCategories(categories)
                    val topLevel = ordered.filter { " › " !in it }
                    ReorderableCategoryList(
                        topLevelCategories = topLevel,
                        allCategories = ordered,
                        categoryIcons = categoryIcons,
                        onReorder = onReorder
                    )
                } else {
                    val filteredCategories = filterCategories(categories, searchQuery)
                    if (filteredCategories.isEmpty()) {
                        EmptyState(
                            glyph = AppGlyph.Search,
                            title = stringResource(R.string.category_manage_no_results),
                            message = if (searchQuery.isNotBlank()) stringResource(R.string.common_no_results_hint) else null
                        )
                    } else {
                        BudgetCategoryList(filteredCategories, budgets, spending, threshold, onEditBudget)
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetScreenSample() {
    BudgetScreen(
        insets = PaddingValues(),
        month = YearMonth.of(2026, 12),
        categories = listOf(
            "Groceries", "Housing", "Eat Out", "Utilities",
            "Utilities › Electric", "Utilities › Home Gas", "Utilities › Other"
        ),
        categoryIcons = emptyMap(),
        budgets = mapOf("Groceries" to 45000L, "Eat Out" to 20000L, "Utilities › Electric" to 12000L, "Utilities › Home Gas" to 8000L),
        spending = mapOf("Groceries" to 12580L, "Eat Out" to 17200L, "Utilities" to 18500L, "Utilities › Electric" to 11000L, "Utilities › Home Gas" to 7500L),
        threshold = 80,
        onMonthChange = {},
        onEditBudget = { _, _ -> },
        onAddCategory = {},
        onAddSubcategory = {},
        onReorder = { _, _, _ -> }
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 900, name = "Budget")
@Composable
private fun BudgetScreenPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) { BudgetScreenSample() }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Budget (dark)")
@Composable
private fun BudgetScreenDarkPreview() {
    WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) { BudgetScreenSample() }
}
