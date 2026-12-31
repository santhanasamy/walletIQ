package com.sparkwave.walletatease.core.designsystem

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.sparkwave.walletatease.core.model.CategoryCatalogSource
import com.sparkwave.walletatease.core.model.IconPackSource

internal val Forest = Color(0xFF3945A4)
private val Mint = Color(0xFFB7F6FA)
private val Ivory = Color(0xFFEEF2FF)
private val Ink = Color(0xFF161D39)
private val MutedInk = Color(0xFF4E5677)

private val trackerColors = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = Mint,
    onPrimaryContainer = Color(0xFF121C54),
    secondary = Color(0xFF5462A7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE4FF),
    onSecondaryContainer = Ink,
    background = Ivory,
    onBackground = Ink,
    surface = Color(0xFFF9FAFF),
    onSurface = Ink,
    surfaceVariant = Color(0xFFDFE6FA),
    onSurfaceVariant = MutedInk,
    surfaceContainer = Color(0xFFEDF0FD),
    surfaceContainerHigh = Color(0xFFE4E9FB),
    outline = Color(0xFF6B7396),
    outlineVariant = Color(0xFFCDD6F3),
    error = Color(0xFFA1372A),
    errorContainer = Color(0xFFFFE7DF),
    onErrorContainer = Color(0xFF761F17)
)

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

private val defaultTypography = Typography()
private val trackerTypography = defaultTypography.copy(
    headlineLarge = defaultTypography.headlineLarge.copy(fontFamily = FontFamily.SansSerif),
    headlineMedium = defaultTypography.headlineMedium.copy(fontFamily = FontFamily.SansSerif),
    headlineSmall = defaultTypography.headlineSmall.copy(fontFamily = FontFamily.SansSerif),
    titleLarge = defaultTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = defaultTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
)

/** Typography for a palette; Ocean and Rose bring their own font family. */
internal fun paletteTypography(palette: ExpensePalette): Typography = when (palette.font) {
    PaletteFont.Default -> trackerTypography
    PaletteFont.Mono -> trackerTypography.copy(
        headlineLarge = trackerTypography.headlineLarge.copy(fontFamily = FontFamily.Monospace),
        headlineMedium = trackerTypography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
        headlineSmall = trackerTypography.headlineSmall.copy(fontFamily = FontFamily.Monospace),
        titleLarge = trackerTypography.titleLarge.copy(fontFamily = FontFamily.Monospace),
        titleMedium = trackerTypography.titleMedium.copy(fontFamily = FontFamily.Monospace),
        titleSmall = trackerTypography.titleSmall.copy(fontFamily = FontFamily.Monospace)
    )
    PaletteFont.Serif -> with(trackerTypography) {
        fun TextStyle.serif() = copy(fontFamily = FontFamily.Serif)
        Typography(
            displayLarge.serif(), displayMedium.serif(), displaySmall.serif(),
            headlineLarge.serif(), headlineMedium.serif(), headlineSmall.serif(),
            titleLarge.serif(), titleMedium.serif(), titleSmall.serif(),
            bodyLarge.serif(), bodyMedium.serif(), bodySmall.serif(),
            labelLarge.serif(), labelMedium.serif(), labelSmall.serif()
        )
    }
}

@Composable
internal fun WalletAtEaseTheme(dark: Boolean = false, palette: ExpensePalette = ExpensePalette.Emerald, content: @Composable () -> Unit) {
    // Preview never runs WalletAtEaseApplication, so load the asset catalog and icon packs here.
    if (LocalInspectionMode.current) {
        if (!CategoryCatalogSource.isInstalled) {
            CategoryCatalogSource.install(LocalContext.current.assets)
        }
        if (!IconPackSource.isInstalled) {
            IconPackSource.install(LocalContext.current.assets)
        }
    }
    val appearance = LocalAppearance.current
    CompositionLocalProvider(LocalAppearance provides appearance.copy(dark = dark, palette = palette)) {
        MaterialTheme(colorScheme = themedColors(
            if (dark) nightColors else trackerColors,
            palette,
            dark
        ), typography = paletteTypography(palette), content = content)
    }
}
