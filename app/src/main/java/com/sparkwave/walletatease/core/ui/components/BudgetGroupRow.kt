package com.sparkwave.walletatease.core.ui.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.BudgetGroup
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.feature.categories.categoryTitle
import com.sparkwave.walletatease.feature.categories.components.CategoryBadge
import androidx.compose.ui.text.style.TextOverflow

/**
 * Displays a budget group with parent-level aggregation and expandable children.
 *
 * - Leaf parents (no children) render as a single non-expandable row
 * - Parents with children show aggregate progress and can be expanded to see child budgets
 * - Shows "n over" badge when children exceed their budgets
 * - Shows "Not budgeted: $X" line when there is unbudgeted spending in children
 *
 * @param group The budget group data with parent and children information
 * @param threshold Budget alert threshold percentage (0-100)
 * @param trailing Optional trailing composable for parent row (e.g., edit pills for Budget tab)
 * @param childTrailing Optional trailing composable for each child row (receives child name and full category)
 */
@Composable
internal fun BudgetGroupRow(
    group: BudgetGroup,
    threshold: Int = 80,
    trailing: (@Composable (parent: String) -> Unit)? = null,
    childTrailing: (@Composable (childName: String, fullCategory: String) -> Unit)? = null
) {
    if (!group.hasChildren) {
        // Leaf parent: render as a single non-expandable row
        BudgetGroupHeader(
            parent = group.parent,
            spent = group.spent,
            limit = group.limit,
            overCount = group.overCount,
            threshold = threshold,
            expandable = false,
            expanded = false,
            onToggle = {},
            trailing = trailing
        )
    } else {
        // Parent with children: expandable row
        var expanded by rememberSaveable(key = group.parent) { mutableStateOf(false) }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BudgetGroupHeader(
                parent = group.parent,
                spent = group.spent,
                limit = group.limit,
                overCount = group.overCount,
                threshold = threshold,
                expandable = true,
                expanded = expanded,
                onToggle = { expanded = !expanded },
                trailing = trailing
            )

            AnimatedVisibility(expanded) {
                Column(
                    Modifier.padding(start = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    group.children.forEach { child ->
                        val fullCategory = "${group.parent} › ${child.name}"
                        // Only show progress bar if child has a budget
                        if (child.limit > 0) {
                            BudgetChildRow(
                                name = child.name,
                                spent = child.spent,
                                limit = child.limit,
                                threshold = threshold,
                                trailing = childTrailing?.let { { it(child.name, fullCategory) } }
                            )
                        } else {
                            // Child has no budget: show just the name and trailing (pill)
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    child.name,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (childTrailing != null) {
                                    childTrailing(child.name, fullCategory)
                                }
                            }
                        }
                    }

                    if (group.unbudgetedSpent > 0) {
                        Text(
                            stringResource(R.string.budget_not_budgeted, dollars(group.unbudgetedSpent)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    // Show unallocated or over-allocated message
                    when {
                        group.unallocated < 0 -> {
                            Text(
                                stringResource(R.string.budget_over_allocated, dollars(-group.unallocated)),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        group.unallocated > 0 && group.hasChildren -> {
                            Text(
                                stringResource(R.string.budget_unallocated, dollars(group.unallocated)),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetGroupHeader(
    parent: String,
    spent: Long,
    limit: Long,
    overCount: Int,
    threshold: Int,
    expandable: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    trailing: (@Composable (parent: String) -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val toggleLabel = stringResource(
        if (expanded) R.string.budget_collapse_desc else R.string.budget_expand_desc,
        categoryTitle(parent)
    )

    val modifier = if (expandable) {
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = toggleLabel, onClick = onToggle)
            .semantics {
                role = Role.Button
                contentDescription = toggleLabel
            }
    } else {
        Modifier.fillMaxWidth()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryBadge(parent)

            Text(
                categoryTitle(parent),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (trailing != null) {
                // Budget tab: always use Row with spacing + chevron slot for alignment
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    trailing(parent)

                    if (overCount > 0) {
                        Box(
                            Modifier
                                .background(colors.error, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                pluralStringResource(R.plurals.budget_children_over, overCount, overCount),
                                color = colors.onError,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    // Reserve space for chevron to keep trailing pills aligned
                    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                        if (expandable) {
                            AppIcon(
                                AppGlyph.Next,
                                Modifier
                                    .size(18.dp)
                                    .rotate(if (expanded) -90f else 90f),
                                description = toggleLabel
                            )
                        }
                    }
                }
            } else {
                // Home/Reports: no trailing, so show text + optional overCount + chevron (no reserved slot)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (limit > 0) {
                            stringResource(R.string.budget_spent_of_limit, dollars(spent), dollars(limit))
                        } else {
                            stringResource(R.string.ledger_budget_not_set)
                        },
                        color = if (limit == 0L) colors.onSurfaceVariant else colors.onSurface,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    if (overCount > 0) {
                        Box(
                            Modifier
                                .background(colors.error, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                pluralStringResource(R.plurals.budget_children_over, overCount, overCount),
                                color = colors.onError,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    if (expandable) {
                        AppIcon(
                            AppGlyph.Next,
                            Modifier
                                .size(18.dp)
                                .rotate(if (expanded) -90f else 90f),
                            description = toggleLabel
                        )
                    }
                }
            }
        }

        if (limit > 0) {
            val ratio = spent.toFloat() / limit
            val progress by animateFloatAsState(ratio.coerceIn(0f, 1f), label = "Budget progress for $parent")
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                color = if (ratio > 1f) colors.error else if (ratio >= threshold / 100f) androidx.compose.ui.graphics.Color(0xFFCF830C) else colors.primary,
                trackColor = colors.surfaceVariant,
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
        }
    }
}

@Composable
private fun BudgetChildRow(
    name: String,
    spent: Long,
    limit: Long,
    threshold: Int,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val isOver = spent > limit

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                name,
                Modifier.weight(1f),
                color = if (isOver) colors.error else colors.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (trailing != null) {
                trailing()
            } else {
                Text(
                    stringResource(R.string.budget_spent_of_limit, dollars(spent), dollars(limit)),
                    color = if (isOver) colors.error else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        val ratio = spent.toFloat() / limit
        val progress by animateFloatAsState(ratio.coerceIn(0f, 1f), label = "Budget progress for $name")
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            color = if (ratio > 1f) colors.error else if (ratio >= threshold / 100f) androidx.compose.ui.graphics.Color(0xFFCF830C) else colors.primary,
            trackColor = colors.surfaceVariant,
            gapSize = 0.dp,
            drawStopIndicator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Budget group row (collapsed)")
@Composable
private fun BudgetGroupRowCollapsedPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BudgetGroupRow(
                    group = com.sparkwave.walletatease.core.model.BudgetGroup(
                        parent = "Utilities",
                        limit = 20000L,
                        allocated = 20000L,
                        unallocated = 0L,
                        spent = 25000L,
                        unbudgetedSpent = 5000L,
                        children = listOf(
                            com.sparkwave.walletatease.core.model.BudgetChild("Electric", 12000L, 11000L),
                            com.sparkwave.walletatease.core.model.BudgetChild("Home Gas", 8000L, 9000L)
                        ),
                        overCount = 1,
                        hasChildren = true
                    ),
                    threshold = 80
                )

                BudgetGroupRow(
                    group = com.sparkwave.walletatease.core.model.BudgetGroup(
                        parent = "Groceries",
                        limit = 45000L,
                        allocated = 0L,
                        unallocated = 45000L,
                        spent = 12580L,
                        unbudgetedSpent = 0L,
                        children = emptyList(),
                        overCount = 0,
                        hasChildren = false
                    ),
                    threshold = 80
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Budget group row (expanded)")
@Composable
private fun BudgetGroupRowExpandedPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                var expanded by rememberSaveable { mutableStateOf(true) }
                BudgetGroupRow(
                    group = com.sparkwave.walletatease.core.model.BudgetGroup(
                        parent = "Utilities",
                        limit = 20000L,
                        allocated = 20000L,
                        unallocated = 0L,
                        spent = 20000L,
                        unbudgetedSpent = 5000L,
                        children = listOf(
                            com.sparkwave.walletatease.core.model.BudgetChild("Electric", 12000L, 11000L),
                            com.sparkwave.walletatease.core.model.BudgetChild("Home Gas", 8000L, 9000L),
                            com.sparkwave.walletatease.core.model.BudgetChild("Water", 0L, 0L)
                        ),
                        overCount = 1,
                        hasChildren = true
                    ),
                    threshold = 80
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Budget group row (dark)")
@Composable
private fun BudgetGroupRowDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BudgetGroupRow(
                    group = com.sparkwave.walletatease.core.model.BudgetGroup(
                        parent = "Utilities",
                        limit = 20000L,
                        allocated = 20000L,
                        unallocated = 0L,
                        spent = 25000L,
                        unbudgetedSpent = 5000L,
                        children = listOf(
                            com.sparkwave.walletatease.core.model.BudgetChild("Electric", 12000L, 11000L),
                            com.sparkwave.walletatease.core.model.BudgetChild("Home Gas", 8000L, 9000L)
                        ),
                        overCount = 1,
                        hasChildren = true
                    ),
                    threshold = 80
                )
            }
        }
    }
}
