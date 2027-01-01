package com.sparkwave.walletatease.feature.budget

import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.EmptyState
import androidx.compose.foundation.layout.PaddingValues
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.MonthSwitcher
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.feature.budget.components.BudgetCategoryList
import com.sparkwave.walletatease.feature.categories.components.filterCategories
import com.sparkwave.walletatease.feature.categories.components.CategoryActionChips
import com.sparkwave.walletatease.feature.categories.orderedCategories
import com.sparkwave.walletatease.feature.settings.categories.components.ReorderableCategoryList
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
    onReorder: (List<String>, Int, Int) -> Unit,
    isTrip: Boolean = false,
    tripBudget: Long? = null
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var reorderMode by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    ScreenContent(insets) {
        if (!isTrip) {
            MonthSwitcher(month, onMonthChange)
        }
        if (isTrip) {
            // Trip budget: single total budget
            PanelCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle(stringResource(R.string.trip_budget_title))
                    Text(
                        stringResource(R.string.trip_budget_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val totalBudget = tripBudget ?: 0L
                    val totalSpending = spending.values.sum()
                    if (totalBudget > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.trip_budget_total_label))
                            Text(dollars(totalBudget), style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.trip_total_spent))
                            Text(dollars(totalSpending), style = MaterialTheme.typography.bodyLarge)
                        }
                        LinearProgressIndicator(
                            progress = { (totalSpending.toFloat() / totalBudget.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(onClick = { onEditBudget(com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET, totalBudget) }) {
                            Text(stringResource(R.string.budget_edit))
                        }
                    } else {
                        // The hint is already shown above, so the empty state carries only the action.
                        EmptyState(
                            glyph = AppGlyph.Budget,
                            title = stringResource(R.string.trip_budget_none),
                            actionLabel = stringResource(R.string.trip_budget_set),
                            onAction = { onEditBudget(com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET, null) }
                        )
                    }
                }
            }
            return@ScreenContent
        }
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
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) { BudgetScreenSample() }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Budget (dark)")
@Composable
private fun BudgetScreenDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) { BudgetScreenSample() }
}
