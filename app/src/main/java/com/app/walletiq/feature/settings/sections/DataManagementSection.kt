package com.app.walletiq.feature.settings.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.ui.components.SettingsRow
import com.app.walletiq.core.ui.components.SettingsRowGroup

@Composable
internal fun DataManagementSection(onBackup: () -> Unit, onRestore: () -> Unit, onExport: () -> Unit) {
    PanelCard {
        SectionTitle(stringResource(R.string.ledger_data_management))
        SettingsRowGroup(
            rows = listOf(
                {
                    SettingsRow(
                        title = stringResource(R.string.ledger_save_backup),
                        onClick = onBackup,
                        glyph = AppGlyph.Backup
                    )
                },
                {
                    SettingsRow(
                        title = stringResource(R.string.ledger_restore_backup),
                        onClick = onRestore,
                        glyph = AppGlyph.Restore
                    )
                },
                {
                    SettingsRow(
                        title = stringResource(R.string.ledger_export_csv_button),
                        onClick = onExport,
                        glyph = AppGlyph.Export
                    )
                }
            )
        )
    }
}
