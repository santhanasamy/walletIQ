package com.sparkwave.walletatease.feature.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/**
 * Reusable category action chips row for the top of category lists.
 * Provides Reorder, Add Category, Add Subcategory, and Search functionality.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryActionChips(
    onReorder: (() -> Unit)?,
    onAddCategory: () -> Unit,
    onAddSubcategory: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    reorderMode: Boolean = false,
    onReorderDone: (() -> Unit)? = null,
    searchExpanded: Boolean = false,
    onSearchExpandedChange: (Boolean) -> Unit = {},
    showSearch: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showSearch && searchExpanded) {
            // Expanded search view with close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.category_search_hint)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                AppIcon(
                                    AppGlyph.Close,
                                    description = stringResource(R.string.common_clear)
                                )
                            }
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge
                )

                IconButton(onClick = { onSearchExpandedChange(false) }) {
                    AppIcon(
                        AppGlyph.Close,
                        description = stringResource(R.string.common_close)
                    )
                }
            }
        } else if (reorderMode) {
            // Reorder mode: hint text + Done button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.category_reorder_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                onReorderDone?.let {
                    OutlinedButton(onClick = it) {
                        Text(stringResource(R.string.category_reorder_done), maxLines = 1)
                    }
                }
            }
        } else {
            // Normal mode: chip row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Reorder chip (optional)
                onReorder?.let { reorderAction ->
                    FilterChip(
                        selected = false,
                        onClick = reorderAction,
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
                }

                // Add Category chip
                FilterChip(
                    selected = false,
                    onClick = onAddCategory,
                    label = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(AppGlyph.Add, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.category_add_new), maxLines = 1)
                        }
                    },
                    modifier = Modifier.wrapContentWidth().testTag("add-new-category")
                )

                // Add Subcategory chip
                FilterChip(
                    selected = false,
                    onClick = onAddSubcategory,
                    label = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(AppGlyph.Add, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.category_add_subcategory), maxLines = 1)
                        }
                    },
                    modifier = Modifier.wrapContentWidth().testTag("add-new-subcategory")
                )

                // Icon-only Search chip (optional)
                if (showSearch) {
                    FilterChip(
                        selected = false,
                        onClick = { onSearchExpandedChange(true) },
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
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Category action chips (light)")
@Composable
private fun CategoryActionChipsPreviewLight() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CategoryActionChips(
                    onReorder = {},
                    onAddCategory = {},
                    onAddSubcategory = {},
                    searchQuery = "",
                    onSearchQueryChange = {}
                )
                CategoryActionChips(
                    onReorder = null,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    searchQuery = "",
                    onSearchQueryChange = {}
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Category action chips (dark)")
@Composable
private fun CategoryActionChipsDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CategoryActionChips(
                    onReorder = {},
                    onAddCategory = {},
                    onAddSubcategory = {},
                    searchQuery = "groceries",
                    onSearchQueryChange = {},
                    searchExpanded = true
                )
                CategoryActionChips(
                    onReorder = {},
                    onAddCategory = {},
                    onAddSubcategory = {},
                    searchQuery = "",
                    onSearchQueryChange = {},
                    reorderMode = true,
                    onReorderDone = {}
                )
            }
        }
    }
}

/**
 * Search used by every category list with a [CategoryActionChips] row: a category matches on its own
 * name, and a parent also stays visible when any of its sub-categories matches.
 */
internal fun filterCategories(categories: List<String>, query: String): List<String> {
    if (query.isBlank()) return categories
    return categories.filter { category ->
        category.contains(query, ignoreCase = true) ||
            categories.any { it.startsWith("$category › ") && it.contains(query, ignoreCase = true) }
    }
}
