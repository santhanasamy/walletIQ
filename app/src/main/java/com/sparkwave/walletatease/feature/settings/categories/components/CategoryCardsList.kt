package com.sparkwave.walletatease.feature.settings.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog

@Composable
internal fun CategoryCardsList(
    topLevelCategories: List<String>,
    categories: List<String>,
    categoryIcons: Map<String, String>,
    isIncome: Boolean,
    onEdit: (String) -> Unit,
    onIconTap: (String) -> Unit,
    onAddSubcategory: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        topLevelCategories.forEach { parent ->
            val subcategories = if (isIncome) {
                emptyList()
            } else {
                categories.filter { it.startsWith("$parent › ") }
            }

            CategoryCard(
                name = parent,
                subcategories = subcategories,
                categoryIcons = categoryIcons,
                isIncome = isIncome,
                isCustom = !categoryCatalog.builtIn.contains(parent) && !isIncome,
                onEdit = onEdit,
                onIconTap = onIconTap,
                onAddSubcategory = onAddSubcategory
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Category cards (light)")
@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Category cards (dark)"
)
@Composable
private fun CategoryCardsListPreview() {
    WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp)) {
            CategoryCardsList(
                topLevelCategories = listOf("Groceries", "Housing", "CustomCat"),
                categories = listOf(
                    "Groceries",
                    "Groceries › Produce",
                    "Groceries › Household",
                    "Housing",
                    "CustomCat",
                    "CustomCat › CustomSub"
                ),
                categoryIcons = emptyMap(),
                isIncome = false,
                onEdit = {},
                onIconTap = {},
                onAddSubcategory = {}
            )
        }
    }
}
