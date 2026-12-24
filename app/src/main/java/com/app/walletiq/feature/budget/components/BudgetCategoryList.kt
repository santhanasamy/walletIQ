package com.app.walletiq.feature.budget.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.PanelCardPadding
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.ui.components.BudgetLine
import com.app.walletiq.dollars
import com.app.walletiq.feature.categories.categoryTitle
import com.app.walletiq.feature.categories.components.CategoryBadge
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

@Composable
internal fun BudgetCategoryList(
    sections: List<BudgetSection>,
    budgets: Map<String, Long>,
    used: Map<String, Long>,
    threshold: Int,
    onEditBudget: (category: String, current: Long?) -> Unit,
    initiallyExpanded: Set<String> = emptySet()
) {
    // Same 10.dp rhythm PanelCard applies to its direct children
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sections.forEachIndexed { index, section ->
            if (index > 0) {
                // Full-width divider between sections (bleeds beyond PanelCard's padding)
                HorizontalDivider(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding).padding(vertical = 10.dp))
            }
            if (section.children.isEmpty()) {
                BudgetRow(section.parent, categoryTitle(section.parent), budgets, used, threshold, onEditBudget)
            } else {
                BudgetParentSection(section, budgets, used, threshold, onEditBudget, section.parent in initiallyExpanded)
            }
        }
    }
}

@Composable
private fun BudgetParentSection(
    section: BudgetSection,
    budgets: Map<String, Long>,
    used: Map<String, Long>,
    threshold: Int,
    onEditBudget: (category: String, current: Long?) -> Unit,
    initiallyExpanded: Boolean
) {
    val parent = section.parent
    var expanded by rememberSaveable(parent) { mutableStateOf(initiallyExpanded) }
    val childLimits = section.children.mapNotNull { budgets[it] }
    val rollUp = childLimits.takeIf { it.isNotEmpty() }?.sum()
    val toggleLabel = stringResource(if (expanded) R.string.budget_collapse_desc else R.string.budget_expand_desc, categoryTitle(parent))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Parent header: roll-up of child budgets, no pill of its own
        Box(Modifier.testTag("budget-section-$parent").clickable(onClickLabel = toggleLabel) { expanded = !expanded }) {
            BudgetLine(
                category = parent,
                used = used[parent] ?: 0L,
                limit = rollUp,
                showSpending = false,
                threshold = threshold,
                leading = { CategoryBadge(parent) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                rollUp?.let(::dollars) ?: stringResource(R.string.ledger_budget_not_set),
                                color = if (rollUp == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                pluralStringResource(R.plurals.budget_children_set, section.children.size, childLimits.size, section.children.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        AppIcon(AppGlyph.Next, Modifier.size(18.dp).rotate(if (expanded) -90f else 90f), description = toggleLabel)
                    }
                }
            )
        }

        AnimatedVisibility(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                section.children.forEach { child ->
                    // Inset divider within subsection (starts after the icon)
                    HorizontalDivider(Modifier.bleed(end = PanelCardPadding).padding(start = 56.dp, top = 10.dp, bottom = 10.dp))
                    Box(Modifier.padding(start = 16.dp)) {
                        BudgetRow(child, categoryTitle(child.substringAfter(" › ")), budgets, used, threshold, onEditBudget)
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetRow(
    category: String,
    title: String,
    budgets: Map<String, Long>,
    used: Map<String, Long>,
    threshold: Int,
    onEditBudget: (category: String, current: Long?) -> Unit
) {
    val limit = budgets[category]
    BudgetLine(
        category = category,
        used = used[category] ?: 0L,
        limit = limit,
        showSpending = false,
        threshold = threshold,
        leading = { CategoryBadge(category) },
        title = title,
        trailing = { BudgetPill(category, limit, onEditBudget) }
    )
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

@Preview(showBackground = true, widthDp = 390, name = "Budget category list (collapsed)")
@Composable
private fun BudgetCategoryListCollapsedPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                BudgetCategoryList(
                    sections = listOf(
                        BudgetSection("Groceries", emptyList()),
                        BudgetSection("Housing", emptyList()),
                        BudgetSection("Utilities", listOf("Utilities › Electric", "Utilities › Gas", "Utilities › Water", "Utilities › Other"))
                    ),
                    budgets = mapOf(
                        "Groceries" to 45000L,
                        "Utilities › Electric" to 12000L,
                        "Utilities › Gas" to 8000L
                    ),
                    used = mapOf(
                        "Groceries" to 12580L,
                        "Utilities" to 25000L,
                        "Utilities › Electric" to 11000L,
                        "Utilities › Gas" to 9000L,
                        "Utilities › Water" to 5000L
                    ),
                    threshold = 80,
                    onEditBudget = { _, _ -> },
                    initiallyExpanded = emptySet()
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Budget category list (expanded)")
@Composable
private fun BudgetCategoryListExpandedPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                BudgetCategoryList(
                    sections = listOf(
                        BudgetSection("Groceries", emptyList()),
                        BudgetSection("Housing", emptyList()),
                        BudgetSection("Utilities", listOf("Utilities › Electric", "Utilities › Gas", "Utilities › Water", "Utilities › Other"))
                    ),
                    budgets = mapOf(
                        "Groceries" to 45000L,
                        "Utilities › Electric" to 12000L,
                        "Utilities › Gas" to 8000L
                    ),
                    used = mapOf(
                        "Groceries" to 12580L,
                        "Utilities" to 25000L,
                        "Utilities › Electric" to 11000L,
                        "Utilities › Gas" to 9000L,
                        "Utilities › Water" to 5000L
                    ),
                    threshold = 80,
                    onEditBudget = { _, _ -> },
                    initiallyExpanded = setOf("Utilities")
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Budget category list (dark, expanded)")
@Composable
private fun BudgetCategoryListDarkPreview() {
    WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                BudgetCategoryList(
                    sections = listOf(
                        BudgetSection("Groceries", emptyList()),
                        BudgetSection("Housing", emptyList()),
                        BudgetSection("Utilities", listOf("Utilities › Electric", "Utilities › Gas", "Utilities › Water", "Utilities › Other"))
                    ),
                    budgets = mapOf(
                        "Groceries" to 45000L,
                        "Utilities › Electric" to 12000L,
                        "Utilities › Gas" to 8000L
                    ),
                    used = mapOf(
                        "Groceries" to 12580L,
                        "Utilities" to 25000L,
                        "Utilities › Electric" to 11000L,
                        "Utilities › Gas" to 9000L,
                        "Utilities › Water" to 5000L
                    ),
                    threshold = 80,
                    onEditBudget = { _, _ -> },
                    initiallyExpanded = setOf("Utilities")
                )
            }
        }
    }
}
