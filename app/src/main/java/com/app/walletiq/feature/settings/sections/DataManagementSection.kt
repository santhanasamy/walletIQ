package com.app.walletiq.feature.settings.sections

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.res.pluralStringResource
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
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DataManagementSection(
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onExport: () -> Unit,
    syncStatus: com.app.walletiq.core.sync.SyncStatus,
    onToggleSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onSyncIssues: () -> Unit = {},
    onReset: () -> Unit = {},
    // Set when another screen links here ("Open Settings › Online sync"): scroll to the switch and flash it.
    highlightSync: Boolean = false,
    onHighlightShown: () -> Unit = {}
) {
    val syncRow = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    val flashColor = MaterialTheme.colorScheme.primary
    LaunchedEffect(highlightSync) {
        if (!highlightSync) return@LaunchedEffect
        try {
            // Let Settings lay out first, so the scroll lands on the row's real position.
            delay(250)
            syncRow.bringIntoView()
            repeat(2) {
                flash.animateTo(1f, tween(250))
                flash.animateTo(0f, tween(450))
            }
        } finally {
            onHighlightShown()
        }
    }
    PanelCard {
        SectionTitle(stringResource(R.string.ledger_data_management))

        // Sync section
        Column {
            Box(
                Modifier
                    .bringIntoViewRequester(syncRow)
                    .drawWithContent {
                        drawContent()
                        drawRect(flashColor.copy(alpha = 0.18f * flash.value))
                    }
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.ledger_sync),
                    checked = syncStatus.enabled,
                    onCheckedChange = onToggleSync,
                    glyph = AppGlyph.Cloud
                )
            }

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
                    color = when {
                        syncStatus.error != null -> MaterialTheme.colorScheme.error
                        // Rejected changes need a look, but sync still works: not an error colour.
                        syncStatus.state == com.app.walletiq.core.sync.SyncStatus.State.ATTENTION -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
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

            // Changes the cloud rejected (quarantined): opens the Couldn't sync page.
            if (syncStatus.quarantinedCount > 0) {
                SettingsRow(
                    title = pluralStringResource(R.plurals.sync_issues_count, syncStatus.quarantinedCount, syncStatus.quarantinedCount),
                    onClick = onSyncIssues,
                    glyph = AppGlyph.Alerts
                )
            }
        }

        HorizontalDivider()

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
                },
                {
                    SettingsRow(
                        title = stringResource(R.string.reset_data_title),
                        onClick = onReset,
                        glyph = AppGlyph.Trash,
                        destructive = true
                    )
                }
            )
        )
    }
}
