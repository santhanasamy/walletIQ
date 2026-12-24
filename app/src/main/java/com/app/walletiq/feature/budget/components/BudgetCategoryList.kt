package com.app.walletiq.feature.budget.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.PanelCardPadding
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.ui.components.BudgetLine
import com.app.walletiq.feature.categories.categoryTitle
import com.app.walletiq.feature.categories.components.CategoryMark
import com.app.walletiq.feature.categories.orderedCategories

private fun Modifier.bleed(start: Dp = 0.dp, end: Dp = 0.dp): Modifier = this.layout { measurable, constraints ->
    // Guard against unbounded width
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    }

    val startPx = start.roundToPx()
    val endPx = end.roundToPx()
    val newMaxWidth = constraints.maxWidth + startPx + endPx
    val childConstraints = constraints.copy(minWidth = newMaxWidth, maxWidth = newMaxWidth)
    val placeable = measurable.measure(childConstraints)
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(-startPx, 0)
    }
}

internal data class BudgetSection(val parent: String, val children: List<String>)

internal fun budgetSections(names: List<String>): List<BudgetSection> {
    val ordered = orderedCategories(names)
    val grouped = ordered.groupBy { it.substringBefore(" › ") }
    return grouped.map { (parent, items) ->
        val children = items.filter { " › " in it }
        BudgetSection(parent, children)
    }
}

internal fun utilityGlyph(category: String): AppGlyph? = when (category) {
    "Utilities" -> AppGlyph.Utilities
    "Utilities › Electric" -> AppGlyph.Electric
    "Utilities › Gas" -> AppGlyph.Gas
    "Utilities › Internet" -> AppGlyph.Internet
    "Utilities › Mobile" -> AppGlyph.Mobile
    "Utilities › Water" -> AppGlyph.Water
    "Utilities › Trash" -> AppGlyph.Trash
    else -> null
}

@Composable
internal fun BudgetCategoryList(
    sections: List<BudgetSection>,
    budgets: Map<String, Long>,
    used: Map<String, Long>,
    threshold: Int
) {
    // Same 10.dp rhythm PanelCard applies to its direct children
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sections.forEachIndexed { index, section ->
        if (index > 0) {
            // Full-width divider between sections (bleeds beyond PanelCard's padding)
            HorizontalDivider(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding).padding(vertical = 10.dp))
        }
        val parent = section.parent
        val parentUsed = used[parent] ?: 0L
        val parentLimit = budgets[parent]

        // Parent row
        BudgetLine(
            category = parent,
            used = parentUsed,
            limit = parentLimit,
            showSpending = false,
            threshold = threshold,
            leading = {
                utilityGlyph(parent)?.let { glyph ->
                    Surface(
                        modifier = Modifier.size(40.dp).testTag("utility-badge-$parent"),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AppIcon(glyph)
                        }
                    }
                } ?: CategoryMark(parent, Modifier.size(40.dp))
            }
        )

        // Children rows
        section.children.forEach { child ->
            // Inset divider within subsection (starts after the icon)
            HorizontalDivider(Modifier.bleed(end = PanelCardPadding).padding(start = 56.dp, top = 10.dp, bottom = 10.dp))
            val childName = categoryTitle(child.substringAfter(" › "))
            val childUsed = used[child] ?: 0L
            val childLimit = budgets[child]
            Box(Modifier.padding(start = 16.dp)) {
                BudgetLine(
                    category = child,
                    used = childUsed,
                    limit = childLimit,
                    showSpending = false,
                    threshold = threshold,
                    leading = {
                        utilityGlyph(child)?.let { glyph ->
                            Surface(
                                modifier = Modifier.size(40.dp).testTag("utility-badge-$child"),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    AppIcon(glyph)
                                }
                            }
                        } ?: CategoryMark(child, Modifier.size(40.dp))
                    },
                    title = childName
                )
            }
        }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Budget category list (light)")
@Composable
private fun BudgetCategoryListPreviewLight() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BudgetCategoryList(
                    sections = listOf(
                        BudgetSection("Groceries", emptyList()),
                        BudgetSection("Utilities", listOf("Utilities › Electric", "Utilities › Gas", "Utilities › Water"))
                    ),
                    budgets = mapOf(
                        "Groceries" to 45000L,
                        "Utilities" to 30000L,
                        "Utilities › Electric" to 12000L,
                        "Utilities › Gas" to 8000L,
                        "Utilities › Water" to 5000L
                    ),
                    used = mapOf(
                        "Groceries" to 12580L,
                        "Utilities" to 25000L,
                        "Utilities › Electric" to 11000L,
                        "Utilities › Gas" to 9000L,
                        "Utilities › Water" to 5000L
                    ),
                    threshold = 80
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Budget category list (dark)")
@Composable
private fun BudgetCategoryListPreviewDark() {
    WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BudgetCategoryList(
                    sections = listOf(
                        BudgetSection("Groceries", emptyList()),
                        BudgetSection("Utilities", listOf("Utilities › Electric", "Utilities › Gas"))
                    ),
                    budgets = mapOf(
                        "Groceries" to 45000L,
                        "Utilities › Electric" to 12000L,
                        "Utilities › Gas" to 8000L
                    ),
                    used = mapOf(
                        "Groceries" to 12580L,
                        "Utilities › Electric" to 11000L,
                        "Utilities › Gas" to 9000L
                    ),
                    threshold = 80
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Utilities over budget")
@Composable
private fun BudgetCategoryListOverBudgetPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BudgetCategoryList(
                    sections = listOf(
                        BudgetSection("Utilities", listOf("Utilities › Electric"))
                    ),
                    budgets = mapOf(
                        "Utilities" to 20000L,
                        "Utilities › Electric" to 10000L
                    ),
                    used = mapOf(
                        "Utilities" to 25000L,
                        "Utilities › Electric" to 15000L
                    ),
                    threshold = 80
                )
            }
        }
    }
}
