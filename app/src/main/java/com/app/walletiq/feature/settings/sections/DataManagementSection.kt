package com.app.walletiq.feature.settings.sections

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.ui.components.SettingsRow
import com.app.walletiq.core.ui.components.SettingsRowGroup
import com.app.walletiq.core.ui.components.SettingsSwitchRow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun DataManagementSection(
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onExport: () -> Unit,
    syncStatus: com.app.walletiq.core.sync.SyncStatus,
    onToggleSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit
) {
    PanelCard {
        SectionTitle(stringResource(R.string.ledger_data_management))

        // Sync section
        Column {
            SettingsSwitchRow(
                title = stringResource(R.string.ledger_sync),
                checked = syncStatus.enabled,
                onCheckedChange = onToggleSync,
                glyph = AppGlyph.Cloud
            )

            if (syncStatus.enabled) {
                Text(
                    text = stringResource(R.string.ledger_sync_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                // Status line
                val statusText = when {
                    syncStatus.state == com.app.walletiq.core.sync.SyncStatus.State.SYNCING -> stringResource(R.string.ledger_sync_status_syncing)
                    syncStatus.error != null -> syncStatus.error
                    syncStatus.dirtyCount > 0 -> stringResource(R.string.ledger_sync_status_waiting, syncStatus.dirtyCount)
                    syncStatus.lastSyncAt != null -> {
                        val formatter = DateTimeFormatter.ofPattern("h:mm a")
                        val time = Instant.ofEpochMilli(syncStatus.lastSyncAt)
                            .atZone(ZoneId.systemDefault())
                            .format(formatter)
                        stringResource(R.string.ledger_sync_status_synced, time)
                    }
                    else -> stringResource(R.string.ledger_sync_status_offline)
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (syncStatus.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                SettingsRow(
                    title = stringResource(R.string.ledger_sync_now),
                    onClick = onSyncNow,
                    glyph = AppGlyph.Refresh,
                    enabled = syncStatus.state != com.app.walletiq.core.sync.SyncStatus.State.SYNCING,
                    showChevron = false
                )
            }
        }

        // Backup section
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
