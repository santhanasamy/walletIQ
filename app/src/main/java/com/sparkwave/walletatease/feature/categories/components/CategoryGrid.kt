package com.sparkwave.walletatease.feature.categories.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.core.model.selectionForParent
import com.sparkwave.walletatease.core.model.selectorParents
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.integerResource
import com.sparkwave.walletatease.core.designsystem.clip
import com.sparkwave.walletatease.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryGrid(selected: String, categories: List<String>, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val nameLimit = integerResource(R.integer.limit_display_name)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        selectorParents(categories).forEach { category ->
            FilterChip(
                selected.substringBefore(" › ") == category,
                { onSelect(selectionForParent(category, categories)) },
                { Text(category.clip(nameLimit), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { CategoryMark(category, Modifier.size(26.dp)) })
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Category grid")
@Composable
private fun CategoryGridPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        CategoryGrid(selected = "Groceries", categories = defaultCategories, onSelect = {})
    }
}
