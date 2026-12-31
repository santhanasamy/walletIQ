package com.sparkwave.walletatease.feature.categories

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.sparkwave.walletatease.feature.settings.SettingsViewModel
import com.sparkwave.walletatease.core.ui.displaySettings

internal val LocalSettings = staticCompositionLocalOf<SettingsViewModel?> { null }
internal val LocalCategoryIcons = staticCompositionLocalOf<Map<String, String>> { emptyMap() }

private val positionOverrides get() = displaySettings?.order.orEmpty()
internal val swatches = listOf(
    Color(0xFF10B981),
    Color(0xFF3B82F6),
    Color(0xFF8B5CF6),
    Color(0xFFD97706),
    Color(0xFFDB5675),
    Color(0xFF1697A6)
)

internal fun categoryPosition(name: String): Int =
    positionOverrides.indexOf(name).takeIf { it >= 0 } ?: Int.MAX_VALUE

@Composable
internal fun categoryTitle(category: String): String {
    return category
}

internal fun orderedCategories(categories: List<String>): List<String> =
    categories.distinct().groupBy { it.substringBefore(" › ") }.entries.sortedBy {
        categoryPosition(
            it.key
        )
    }
        .flatMap { (_, group) -> group.sortedWith(compareBy({ " › " in it }, { categoryPosition(it) })) }

internal fun categoryBudgetSpending(category: String, spending: Map<String, Long>): Long =
    spending.entries.sumOf { (name, cents) -> if (name == category || name.startsWith("$category › ")) cents else 0L }
