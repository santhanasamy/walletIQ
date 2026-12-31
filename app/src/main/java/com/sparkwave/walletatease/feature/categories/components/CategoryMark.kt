package com.sparkwave.walletatease.feature.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PackIcon
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.resolveIconKey
import com.sparkwave.walletatease.core.ui.displaySettings
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.categories.swatches

private val categoryColors get() = displaySettings?.colors.orEmpty()

internal fun markIconKey(assigned: String?, override: String?, category: String): String? {
    // 1. Override icon (used in special contexts, takes precedence)
    if (override != null) {
        resolveIconKey(override)?.let { return it }
    }

    // 2. User-assigned icon from LocalCategoryIcons
    if (assigned != null) {
        resolveIconKey(assigned)?.let { return it }
    }

    // 3. Catalog default icon for the category
    val catalogKey = categoryCatalog.defaultIconKey(category)
    if (catalogKey != null) {
        resolveIconKey(catalogKey)?.let { return it }
    }

    // 4. Fallback to "tag"
    return "tag"
}

@Composable
internal fun CategoryMark(
    category: String,
    modifier: Modifier = Modifier,
    override: String? = null
) {
    val assigned = LocalCategoryIcons.current[category]
    val iconKey = markIconKey(assigned, override, category)

    // Compute color index from category name hash for consistency
    val colorIndex = categoryColors[category] ?: category.hashCode().let { if (it < 0) -it else it }
    val color = swatches[colorIndex % swatches.size]

    Surface(modifier.size(36.dp), shape = CircleShape, color = color.copy(alpha = 0.16f)) {
        Box(
            Modifier
                .padding(6.dp)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (iconKey != null) {
                PackIcon(key = iconKey, tint = color)
            }
        }
    }
}

@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Category marks (dark)"
)
@Composable
private fun CategoryMarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Groceries",
                "Housing",
                "Eat Out",
                "Transport",
                "Health",
                "Other"
            ).forEach { CategoryMark(it) }
        }
    }
}
