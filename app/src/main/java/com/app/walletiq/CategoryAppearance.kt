package com.app.walletiq

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.app.walletiq.CategoryMark
import com.app.walletiq.categoryPosition
import com.app.walletiq.financeIcons

internal val nightColors = darkColorScheme(
    primary = Color(0xFF9DEAF5), onPrimary = Color(0xFF063641),
    primaryContainer = Color(0xFF294280), onPrimaryContainer = Color(0xFFD9EDFF),
    secondary = Color(0xFFCCC1FF), secondaryContainer = Color(0xFF32295C),
    onSecondaryContainer = Color(0xFFEEE4FF),
    background = Color(0xFF0B1025), surface = Color(0xFF141C37),
    onSurface = Color(0xFFEBEEFF), onSurfaceVariant = Color(0xFFBDC8ED),
    surfaceVariant = Color(0xFF28365B), outlineVariant = Color(0xFF435480),
    surfaceContainer = Color(0xFF192547), surfaceContainerHigh = Color(0xFF233156)
)

internal enum class ExpensePalette(
    val label: String, val primary: Color, val glow: Color, val deep: Color
) {
    Indigo("Indigo", Color(0xFF3945A4), Color(0xFF9DEAF5), Color(0xFF121C4A)),
    Emerald("Emerald", Color(0xFF047857), Color(0xFF34D399), Color(0xFF0F172A)),
    Amber("Amber", Color(0xFF855016), Color(0xFFFDD198), Color(0xFF3E250D)),
    Orchid("Orchid", Color(0xFF6D389D), Color(0xFFE5BCFF), Color(0xFF35204E)),
    Slate("Slate", Color(0xFF36566A), Color(0xFFAED8ED), Color(0xFF172D39))
}

internal fun themedColors(base: ColorScheme, palette: ExpensePalette, dark: Boolean): ColorScheme {
    val primary = if (dark) palette.glow else palette.primary
    val background = if (palette == ExpensePalette.Emerald) { if (dark) Color(0xFF0F172A) else Color(0xFFF8FAFC) } else if (dark) lerp(Color(0xFF0A1016), palette.deep, 0.37f)
        else lerp(Color.White, palette.glow, 0.17f)
    val surface = if (palette == ExpensePalette.Emerald) { if (dark) Color(0xFF1E293B) else Color.White } else if (dark) lerp(Color(0xFF111922), palette.deep, 0.45f)
        else lerp(Color.White, palette.primary, 0.033f)
    val onSurface = if (dark) Color(0xFFF0F3F8) else palette.deep
    val container = if (dark) lerp(surface, palette.primary, 0.55f) else lerp(Color.White, palette.glow, 0.63f)
    return base.copy(
        primary = primary,
        onPrimary = if (dark) palette.deep else Color.White,
        primaryContainer = container,
        onPrimaryContainer = onSurface,
        secondary = primary,
        onSecondary = if (dark) palette.deep else Color.White,
        secondaryContainer = container,
        onSecondaryContainer = onSurface,
        background = background,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = lerp(surface, palette.primary, if (dark) 0.30f else 0.12f),
        onSurfaceVariant = if (dark) Color(0xFFC4CAD5) else lerp(palette.deep, Color.White, 0.27f),
        outlineVariant = lerp(surface, primary, if (dark) 0.31f else 0.22f),
        surfaceContainer = lerp(surface, palette.primary, if (dark) 0.16f else 0.06f),
        surfaceContainerHigh = lerp(surface, palette.primary, if (dark) 0.24f else 0.09f)
    )
}

internal data class Appearance(
    val dark: Boolean, val palette: ExpensePalette,
    val change: (Boolean) -> Unit, val selectPalette: (ExpensePalette) -> Unit,
    val followSystem: Boolean = false, val useSystem: () -> Unit = {}
)
internal val LocalAppearance = staticCompositionLocalOf { Appearance(false, ExpensePalette.Indigo, {}, {}) }

@Composable
internal fun PalettePicker(appearance: Appearance) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("Theme") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ExpensePalette.entries.forEach { palette ->
                DropdownMenuItem(
                    text = { Text(if (palette == appearance.palette) palette.label + " âœ“" else palette.label) },
                    leadingIcon = { Box(Modifier.size(15.dp).background(palette.primary, CircleShape)) },
                    onClick = { appearance.selectPalette(palette); open = false }
                )
            }
        }
    }
}

internal val LocalCategoryIcons = staticCompositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
internal fun categoryTitle(category: String): String {
    return category
}

internal fun orderedCategories(categories: List<String>): List<String> =
    categories.distinct().groupBy { it.substringBefore(" â€º ") }.entries.sortedBy {
        categoryPosition(
            it.key
        )
    }
        .flatMap { (_, group) -> group.sortedWith(compareBy({ " â€º " in it }, { categoryPosition(it) })) }

internal fun categoryBudgetSpending(category: String, spending: Map<String, Long>): Long =
    spending.entries.sumOf { (name, cents) -> if (name == category || name.startsWith("$category â€º ")) cents else 0L }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryIconChoices(selected: String, onSelect: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    OutlinedButton(onClick = { search = ""; show = true }) {
        CategoryMark(selected, Modifier.size(24.dp), override = selected)
        Spacer(Modifier.width(8.dp))
        Text("Choose icon")
    }
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        title = { Text("Category icons") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(search, { search = it }, label = { Text("Search icons") }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    financeIcons.filter { it.contains(search.trim(), ignoreCase = true) }.forEach { name ->
                        item(key = name) {
                            TextButton(onClick = { onSelect(name); show = false }) {
                                CategoryMark(name, Modifier.size(28.dp), override = name)
                                Spacer(Modifier.width(8.dp))
                                Text(name)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { show = false }) { Text("Close") } }
    )
}
