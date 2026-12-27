package com.app.walletiq.feature.settings.sections

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.ui.components.SettingsRow
import com.app.walletiq.core.ui.components.SettingsRowGroup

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
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Surface { LegalSection(onPrivacy = {}, onTerms = {}) }
    }
}
