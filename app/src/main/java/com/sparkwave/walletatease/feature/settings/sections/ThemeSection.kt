package com.sparkwave.walletatease.feature.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.Appearance
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.LocalAppearance
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.paletteTypography

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemeSection() {
    val appearance = LocalAppearance.current
    PanelCard {
        SectionTitle(stringResource(R.string.category_theme))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ExpensePalette.entries.forEach { palette ->
                FilterChip(
                    selected = appearance.palette == palette,
                    onClick = { appearance.selectPalette(palette) },
                    label = { Text(stringResource(palette.labelRes), fontFamily = paletteTypography(palette).titleMedium.fontFamily) },
                    leadingIcon = {
                        Surface(
                            Modifier.size(16.dp),
                            shape = CircleShape,
                            color = palette.primary
                        ) {}
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Theme settings")
@Composable
private fun ThemeSectionPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        CompositionLocalProvider(
            LocalAppearance provides Appearance(
                false,
                ExpensePalette.Emerald,
                {},
                {}
            )
        ) {
            ThemeSection()
        }
    }
}
