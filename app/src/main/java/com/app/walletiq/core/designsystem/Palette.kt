package com.app.walletiq.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.app.walletiq.R

internal enum class ExpensePalette(
    @androidx.annotation.StringRes val labelRes: Int, val primary: Color, val glow: Color, val deep: Color
) {
    Indigo(R.string.category_palette_indigo, Color(0xFF3945A4), Color(0xFF9DEAF5), Color(0xFF121C4A)),
    Emerald(R.string.category_palette_emerald, Color(0xFF047857), Color(0xFF34D399), Color(0xFF0F172A)),
    Amber(R.string.category_palette_amber, Color(0xFF855016), Color(0xFFFDD198), Color(0xFF3E250D)),
    Orchid(R.string.category_palette_orchid, Color(0xFF6D389D), Color(0xFFE5BCFF), Color(0xFF35204E)),
    Slate(R.string.category_palette_slate, Color(0xFF36566A), Color(0xFFAED8ED), Color(0xFF172D39))
}

internal data class Appearance(
    val dark: Boolean, val palette: ExpensePalette,
    val change: (Boolean) -> Unit, val selectPalette: (ExpensePalette) -> Unit,
    val followSystem: Boolean = false, val useSystem: () -> Unit = {}
)
internal val LocalAppearance = staticCompositionLocalOf { Appearance(false, ExpensePalette.Indigo, {}, {}) }
