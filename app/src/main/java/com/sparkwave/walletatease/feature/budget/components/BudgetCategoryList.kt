package com.sparkwave.walletatease.feature.budget.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCardPadding
import com.sparkwave.walletatease.core.designsystem.bleed
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.components.BudgetGroupRow
import com.sparkwave.walletatease.core.model.budgetGroups
import com.sparkwave.walletatease.core.model.budgetSpending
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.feature.categories.categoryTitle
import com.sparkwave.walletatease.feature.categories.orderedCategories

@Composable
internal fun BudgetCategoryList(
    categories: List<String>,
    budgets: Map<String, Long>,
    spending: Map<String, Long>,
    threshold: Int,
    onEditBudget: (category: String, current: Long?) -> Unit
) {
    val remappedSpending = budgetSpending(spending, categories)
    val groups = budgetGroups(budgets, remappedSpending, orderedCategories(categories), 1)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        groups.forEachIndexed { index, group ->
            if (index > 0) {
                // Full-width divider between groups (bleeds beyond PanelCard's padding)
                HorizontalDivider(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding).padding(vertical = 10.dp))
            }

            BudgetGroupRow(
                group = group,
                threshold = threshold,
                trailing = { parent ->
                    // Every category row has its own Set/Edit pill, including parents with children
                    BudgetPill(parent, budgets[parent], onEditBudget)
                },
                childTrailing = { _, fullCategory ->
                    // Show pill for each child
                    BudgetPill(fullCategory, budgets[fullCategory], onEditBudget)
                }
            )
        }
    }
}

@Composable
private fun BudgetPill(category: String, limit: Long?, onEditBudget: (category: String, current: Long?) -> Unit) {
    val description = stringResource(R.string.budget_edit_desc, categoryTitle(category))
    Surface(
        onClick = { onEditBudget(category, limit) },
        modifier = Modifier
            .width(132.dp)
            .height(36.dp)
            .testTag("budget-pill-$category")
            .semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left 70%: amount or "Set" text
            Box(
                Modifier.weight(0.7f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    limit?.let { dollars(it) } ?: stringResource(R.string.budget_set_label),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Vertical divider
            VerticalDivider(
                Modifier.padding(vertical = 6.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.3f)
            )
            // Right 30%: Edit or Add icon
            Box(
                Modifier.weight(0.3f),
                contentAlignment = Alignment.Center
            ) {
                AppIcon(
                    if (limit != null) AppGlyph.Edit else AppGlyph.Add,
                    Modifier.size(18.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Budget category list")
@Composable
private fun BudgetCategoryListPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                BudgetCategoryList(
                    categories = listOf(
                        "Groceries", "Housing", "Utilities",
                        "Utilities › Electric", "Utilities › Home Gas", "Utilities › Water", "Utilities › Other"
                    ),
                    budgets = mapOf(
                        "Groceries" to 45000L,
                        "Utilities › Electric" to 12000L,
                        "Utilities › Home Gas" to 8000L
                    ),
                    spending = mapOf(
                        "Groceries" to 12580L,
                        "Utilities" to 1000L,
                        "Utilities › Electric" to 11000L,
                        "Utilities › Home Gas" to 9000L,
                        "Utilities › Water" to 5000L
                    ),
                    threshold = 80,
                    onEditBudget = { _, _ -> }
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Budget category list (dark)")
@Composable
private fun BudgetCategoryListDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                BudgetCategoryList(
                    categories = listOf(
                        "Groceries", "Housing", "Utilities",
                        "Utilities › Electric", "Utilities › Home Gas", "Utilities › Water", "Utilities › Other"
                    ),
                    budgets = mapOf(
                        "Groceries" to 45000L,
                        "Utilities › Electric" to 12000L,
                        "Utilities › Home Gas" to 8000L
                    ),
                    spending = mapOf(
                        "Groceries" to 12580L,
                        "Utilities" to 1000L,
                        "Utilities › Electric" to 11000L,
                        "Utilities › Home Gas" to 9000L,
                        "Utilities › Water" to 5000L
                    ),
                    threshold = 80,
                    onEditBudget = { _, _ -> }
                )
            }
        }
    }
}
