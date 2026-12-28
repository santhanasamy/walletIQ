package com.app.walletiq.feature.categories.components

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
import com.app.walletiq.core.model.defaultCategories
import com.app.walletiq.core.model.selectionForParent
import com.app.walletiq.core.model.selectorParents
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.integerResource
import com.app.walletiq.core.designsystem.clip
import com.app.walletiq.R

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
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        CategoryGrid(selected = "Groceries", categories = defaultCategories, onSelect = {})
    }
}
