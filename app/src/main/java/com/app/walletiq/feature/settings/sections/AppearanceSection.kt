package com.app.walletiq.feature.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.Appearance
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.LocalAppearance
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.designsystem.WalletIQTheme
import androidx.compose.runtime.CompositionLocalProvider

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSection() {
    val appearance = LocalAppearance.current
    PanelCard {
        SectionTitle(stringResource(R.string.settings_appearance))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                !appearance.followSystem && !appearance.dark,
                { appearance.change(false) },
                { Text(stringResource(R.string.settings_light)) })
            FilterChip(
                !appearance.followSystem && appearance.dark,
                { appearance.change(true) },
                { Text(stringResource(R.string.settings_dark)) })
            FilterChip(appearance.followSystem, appearance.useSystem, { Text(stringResource(R.string.settings_system)) })
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Appearance settings")
@Composable
private fun AppearanceSectionPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        CompositionLocalProvider(
            LocalAppearance provides Appearance(
                false,
                ExpensePalette.Emerald,
                {},
                {},
                followSystem = true
            )
        ) {
            AppearanceSection()
        }
    }
}
