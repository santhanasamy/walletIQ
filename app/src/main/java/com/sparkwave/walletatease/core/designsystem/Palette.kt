package com.sparkwave.walletatease.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.sparkwave.walletatease.R

internal enum class ExpensePalette(
    @androidx.annotation.StringRes val labelRes: Int, val primary: Color, val glow: Color, val deep: Color,
    val font: PaletteFont = PaletteFont.Default
) {
    Indigo(R.string.category_palette_indigo, Color(0xFF3945A4), Color(0xFF9DEAF5), Color(0xFF121C4A)),
    Emerald(R.string.category_palette_emerald, Color(0xFF047857), Color(0xFF34D399), Color(0xFF0F172A)),
    Amber(R.string.category_palette_amber, Color(0xFF855016), Color(0xFFFDD198), Color(0xFF3E250D)),
    Orchid(R.string.category_palette_orchid, Color(0xFF6D389D), Color(0xFFE5BCFF), Color(0xFF35204E)),
    Slate(R.string.category_palette_slate, Color(0xFF36566A), Color(0xFFAED8ED), Color(0xFF172D39)),
    Ocean(R.string.category_palette_ocean, Color(0xFF00658F), Color(0xFF7FD3FF), Color(0xFF0B2638), PaletteFont.Mono),
    Rose(R.string.category_palette_rose, Color(0xFFA23B5B), Color(0xFFFFB1C5), Color(0xFF3F1222), PaletteFont.Serif)
}

/** Font style a palette applies: Default keeps the base sans, Mono sets headings in monospace, Serif sets every style in serif. */
internal enum class PaletteFont { Default, Mono, Serif
}

internal data class Appearance(
    val dark: Boolean, val palette: ExpensePalette,
    val change: (Boolean) -> Unit, val selectPalette: (ExpensePalette) -> Unit,
    val followSystem: Boolean = false, val useSystem: () -> Unit = {}
)
internal val LocalAppearance = staticCompositionLocalOf { Appearance(false, ExpensePalette.Indigo, {}, {}) }
