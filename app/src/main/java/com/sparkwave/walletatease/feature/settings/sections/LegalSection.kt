package com.sparkwave.walletatease.feature.settings.sections

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.components.SettingsRow
import com.sparkwave.walletatease.core.ui.components.SettingsRowGroup

/** Settings card linking to the Privacy Policy and Terms & Conditions pages. */
@Composable
internal fun LegalSection(onPrivacy: () -> Unit, onTerms: () -> Unit) {
    PanelCard {
        SectionTitle(stringResource(R.string.settings_legal))
        SettingsRowGroup(
            rows = listOf(
                {
                    SettingsRow(
                        title = stringResource(R.string.legal_privacy_title),
                        onClick = onPrivacy,
                        glyph = AppGlyph.Lock
                    )
                },
                {
                    SettingsRow(
                        title = stringResource(R.string.legal_terms_title),
                        onClick = onTerms,
                        glyph = AppGlyph.Eye
                    )
                }
            )
        )
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun LegalSectionPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface { LegalSection(onPrivacy = {}, onTerms = {}) }
    }
}
