package com.sparkwave.walletatease.feature.settings.categories

import com.sparkwave.walletatease.core.ui.components.EmptyStateSize
import com.sparkwave.walletatease.core.ui.components.EmptyState
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.resolveIconKey
import com.sparkwave.walletatease.feature.categories.orderedCategories
import com.sparkwave.walletatease.feature.settings.categories.components.CategorySearch
import com.sparkwave.walletatease.feature.settings.categories.components.ExpenseIncomeToggle
import com.sparkwave.walletatease.feature.settings.categories.components.CategoryCardsList
import com.sparkwave.walletatease.feature.settings.categories.components.ReorderableCategoryList

@Composable
internal fun ManageCategoriesScreen(
    categories: List<String>,
    categoryIcons: Map<String, String>,
    onOpenEditor: (CategoryEditState) -> Unit,
    onReorder: (List<String>, Int, Int) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showIncome by rememberSaveable { mutableStateOf(false) }
    var reorderMode by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpenseIncomeToggle(
            showIncome = showIncome,
            onToggle = { showIncome = it }
        )

        // Search controls (expandable or collapsed)
        if (!showIncome) {
            if (searchExpanded) {
                // Expanded search view with close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.category_search_hint)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    AppIcon(
                                        AppGlyph.Close,
                                        description = stringResource(R.string.common_clear)
                                    )
                                }
                            }
                        },
                        textStyle = androidx.compose.material3.MaterialTheme.typography.bodyLarge
                    )

                    IconButton(onClick = { searchExpanded = false }) {
                        AppIcon(
                            AppGlyph.Close,
                            description = stringResource(R.string.common_close)
                        )
                    }
                }
            } else {
                // Collapsed controls: Reorder, Add New, Search chips in single row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (reorderMode) {
                        Text(
                            text = stringResource(R.string.category_reorder_hint),
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { reorderMode = false }
                        ) {
                            Text(stringResource(R.string.category_reorder_done), maxLines = 1)
                        }
                    } else {
                        FilterChip(
                            selected = false,
                            onClick = { reorderMode = true },
                            label = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIcon(AppGlyph.Drag, modifier = Modifier.size(16.dp))
                                    Text(stringResource(R.string.category_reorder), maxLines = 1)
                                }
                            },
                            modifier = Modifier.wrapContentWidth()
                        )

                        FilterChip(
                            selected = false,
                            onClick = {
                                onOpenEditor(CategoryEditState(
                                    originalName = null,
                                    currentName = "",
                                    selectedIcon = "tag",
                                    isIncome = false,
                                    isCustom = true,
                                    focusOnIcons = false,
                                    parent = null,
                                    error = null
                                ))
                            },
                            label = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIcon(AppGlyph.Add, modifier = Modifier.size(16.dp))
                                    Text(stringResource(R.string.category_add_new), maxLines = 1)
                                }
                            },
                            modifier = Modifier.wrapContentWidth()
                        )

                        // Icon-only Search chip
                        FilterChip(
                            selected = false,
                            onClick = { searchExpanded = true },
                            label = {
                                AppIcon(
                                    AppGlyph.Search,
                                    modifier = Modifier.size(16.dp),
                                    description = stringResource(R.string.common_search)
                                )
                            },
                            modifier = Modifier.wrapContentWidth()
                        )
                    }
                }
            }
        } else {
            // For income, show simple search
            CategorySearch(
                query = searchQuery,
                onQueryChange = { searchQuery = it }
            )
        }

        if (showIncome) {
            val incomeTypes = categoryCatalog.incomeTypes
            val filteredIncome = if (searchQuery.isBlank()) {
                incomeTypes
            } else {
                incomeTypes.filter { it.contains(searchQuery, ignoreCase = true) }
            }

            if (filteredIncome.isEmpty()) {
                EmptyState(
                    glyph = AppGlyph.Search,
                    title = stringResource(R.string.category_manage_no_results),
                    message = if (searchQuery.isNotBlank()) stringResource(R.string.common_no_results_hint) else null,
                    size = EmptyStateSize.Page
                )
            } else {
                CategoryCardsList(
                    topLevelCategories = filteredIncome,
                    categories = emptyList(),
                    categoryIcons = categoryIcons,
                    isIncome = true,
                    onEdit = { name ->
                        val selectedIcon = resolveIconKey(categoryIcons[name]) ?: categoryCatalog.defaultIconKey(name) ?: "tag"
                        onOpenEditor(CategoryEditState(
                            originalName = name,
                            currentName = name,
                            selectedIcon = selectedIcon,
                            isIncome = true,
                            isCustom = false,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ))
                    },
                    onIconTap = { name ->
                        val selectedIcon = resolveIconKey(categoryIcons[name]) ?: categoryCatalog.defaultIconKey(name) ?: "tag"
                        onOpenEditor(CategoryEditState(
                            originalName = name,
                            currentName = name,
                            selectedIcon = selectedIcon,
                            isIncome = true,
                            isCustom = false,
                            focusOnIcons = true,
                            parent = null,
                            error = null
                        ))
                    },
                    onAddSubcategory = {}
                )
            }
        } else {
            val ordered = orderedCategories(categories)
            val topLevel = ordered.filter { " › " !in it }
            val filteredTopLevel = if (searchQuery.isBlank()) {
                topLevel
            } else {
                topLevel.filter { parent ->
                    parent.contains(searchQuery, ignoreCase = true) ||
                    ordered.any { it.startsWith("$parent › ") && it.contains(searchQuery, ignoreCase = true) }
                }
            }

            if (filteredTopLevel.isEmpty()) {
                EmptyState(
                    glyph = AppGlyph.Search,
                    title = stringResource(R.string.category_manage_no_results),
                    message = if (searchQuery.isNotBlank()) stringResource(R.string.common_no_results_hint) else null,
                    size = EmptyStateSize.Page
                )
            } else {
                if (reorderMode) {
                    ReorderableCategoryList(
                        topLevelCategories = filteredTopLevel,
                        allCategories = ordered,
                        categoryIcons = categoryIcons,
                        onReorder = onReorder
                    )
                } else {
                    CategoryCardsList(
                        topLevelCategories = filteredTopLevel,
                        categories = ordered,
                        categoryIcons = categoryIcons,
                        isIncome = false,
                        onEdit = { name ->
                            val leaf = name.substringAfterLast(" › ")
                            val parent = if (" › " in name) name.substringBefore(" › ") else null
                            val selectedIcon = resolveIconKey(categoryIcons[name]) ?: categoryCatalog.defaultIconKey(name) ?: "tag"
                            onOpenEditor(CategoryEditState(
                                originalName = name,
                                currentName = leaf,
                                selectedIcon = selectedIcon,
                                isIncome = false,
                                isCustom = !categoryCatalog.builtIn.contains(name),
                                focusOnIcons = false,
                                parent = parent,
                                error = null
                            ))
                        },
                        onIconTap = { name ->
                            val leaf = name.substringAfterLast(" › ")
                            val parent = if (" › " in name) name.substringBefore(" › ") else null
                            val selectedIcon = resolveIconKey(categoryIcons[name]) ?: categoryCatalog.defaultIconKey(name) ?: "tag"
                            onOpenEditor(CategoryEditState(
                                originalName = name,
                                currentName = leaf,
                                selectedIcon = selectedIcon,
                                isIncome = false,
                                isCustom = !categoryCatalog.builtIn.contains(name),
                                focusOnIcons = true,
                                parent = parent,
                                error = null
                            ))
                        },
                        onAddSubcategory = { parent ->
                            onOpenEditor(CategoryEditState(
                                originalName = null,
                                currentName = "",
                                selectedIcon = categoryCatalog.defaultIconKey(parent) ?: "tag",
                                isIncome = false,
                                isCustom = true,
                                focusOnIcons = false,
                                parent = parent,
                                error = null
                            ))
                        }
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Manage Categories (light)")
@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Manage Categories (dark)"
)
@Composable
private fun ManageCategoriesScreenPreview() {
    WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp)) {
            ManageCategoriesScreen(
                categories = listOf(
                    "Groceries",
                    "Groceries › Produce",
                    "Groceries › Household",
                    "Housing",
                    "Eat Out",
                    "Eat Out › Breakfast",
                    "CustomCategory"
                ),
                categoryIcons = emptyMap(),
                onOpenEditor = {},
                onReorder = { _, _, _ -> }
            )
        }
    }
}
