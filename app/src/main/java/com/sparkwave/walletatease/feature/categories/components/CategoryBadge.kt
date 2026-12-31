package com.sparkwave.walletatease.feature.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog

internal fun categoryGlyph(category: String): AppGlyph? {
    val iconKey = categoryCatalog.iconKey(category) ?: return null
    return AppGlyph.entries.find { it.name == iconKey }
}

@Composable
internal fun CategoryBadge(category: String, modifier: Modifier = Modifier) {
    val glyph = categoryGlyph(category)
    if (glyph != null) {
        Surface(
            modifier = modifier.size(40.dp).testTag("utility-badge-$category"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(glyph)
            }
        }
    } else {
        val iconKey = categoryCatalog.iconKey(category)
        Box(modifier = modifier.testTag("utility-badge-$category")) {
            CategoryMark(category, Modifier.size(40.dp), override = iconKey)
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Category badges (light)")
@Composable
private fun CategoryBadgePreviewLight() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CategoryBadge("Utilities")
                CategoryBadge("Utilities › Electric")
                CategoryBadge("Utilities › Water")
                CategoryBadge("Groceries")
                CategoryBadge("Eat Out")
                CategoryBadge("Unknown")
            }
        }
    }
}

@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Category badges (dark)"
)
@Composable
private fun CategoryBadgePreviewDark() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface {
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CategoryBadge("Utilities")
                CategoryBadge("Utilities › Home Gas")
                CategoryBadge("Utilities › Internet")
                CategoryBadge("Housing")
                CategoryBadge("Transport")
                CategoryBadge("CustomCategory")
            }
        }
    }
}
