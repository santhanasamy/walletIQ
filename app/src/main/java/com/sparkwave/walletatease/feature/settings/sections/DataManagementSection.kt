package com.sparkwave.walletatease.feature.settings.sections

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.sync.SyncStatus
import com.sparkwave.walletatease.core.ui.components.SettingsRow
import com.sparkwave.walletatease.core.ui.components.SettingsRowGroup
import com.sparkwave.walletatease.core.ui.components.SettingsSwitchRow
import com.sparkwave.walletatease.core.ui.asString
import com.sparkwave.walletatease.feature.accountlink.LocalLinkedAccount
import com.sparkwave.walletatease.feature.accountlink.accountSyncLine
import com.sparkwave.walletatease.feature.accountlink.rememberMinuteNow
import com.sparkwave.walletatease.feature.authentication.GoogleProfile
import com.sparkwave.walletatease.feature.authentication.LocalProfile
import com.sparkwave.walletatease.feature.authentication.LocalSignOut
import kotlinx.coroutines.delay

internal const val ACCOUNT_SYNC_LINE_TAG = "account_sync_line"
internal const val SYNC_ERROR_TEXT_TAG = "sync_error_text"

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DataManagementSection(
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onExport: () -> Unit,
    syncStatus: com.sparkwave.walletatease.core.sync.SyncStatus,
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

            val profile = LocalProfile.current
            val signOut = LocalSignOut.current
            val signedOut = profile == null

            // Which account the Personal ledger syncs to, and how (S2). Hidden while not bound.
            val now = rememberMinuteNow()
            accountSyncLine(syncStatus, LocalLinkedAccount.current, signedIn = !signedOut, now = now)?.let { line ->
                Text(
                    text = line.asString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        signedOut || !syncStatus.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                        syncStatus.state == com.sparkwave.walletatease.core.sync.SyncStatus.State.ERROR -> MaterialTheme.colorScheme.error
                        // Rejected changes need a look, but sync still works: not an error colour.
                        syncStatus.state == com.sparkwave.walletatease.core.sync.SyncStatus.State.ATTENTION -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag(ACCOUNT_SYNC_LINE_TAG)
                )
            }

            if (signedOut) {
                // Signed-out state: sync is paused, offer to sign in
                if (syncStatus.enabled) {
                    Text(
                        text = stringResource(R.string.settings_sync_signed_out_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("sync_signed_out_hint")
                    )
                }
                SettingsRow(
                    title = stringResource(R.string.settings_sync_sign_in),
                    onClick = { signOut?.invoke() },
                    glyph = AppGlyph.Person,
                    modifier = Modifier.testTag("sync_sign_in")
                )
            } else if (syncStatus.enabled) {
                // Normal signed-in sync UI
                Text(
                    text = stringResource(R.string.ledger_sync_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                // The raw error text stays (R14); the account line above only uses UiText.
                syncStatus.error?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag(SYNC_ERROR_TEXT_TAG)
                    )
                }

                SettingsRow(
                    title = stringResource(R.string.ledger_sync_now),
                    onClick = onSyncNow,
                    glyph = AppGlyph.Refresh,
                    enabled = syncStatus.state != com.sparkwave.walletatease.core.sync.SyncStatus.State.SYNCING,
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

@Composable
private fun DataManagementPreview(status: SyncStatus, signedIn: Boolean) {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        CompositionLocalProvider(
            LocalLinkedAccount provides "sa•••@gmail.com",
            LocalProfile provides if (signedIn) GoogleProfile("Sam", "sam@gmail.com", null) else null
        ) {
            DataManagementSection(onBackup = {}, onRestore = {}, onExport = {}, syncStatus = status, onToggleSync = {}, onSyncNow = {})
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Data management, synced")
@Composable
private fun DataManagementSyncedPreview() {
    val now = System.currentTimeMillis()
    DataManagementPreview(
        SyncStatus(true, SyncStatus.State.IDLE, now - 120_000, 0, null, personalLastSyncAt = now - 120_000),
        signedIn = true
    )
}

@Preview(showBackground = true, widthDp = 390, name = "Data management, sync off")
@Composable
private fun DataManagementSyncOffPreview() {
    DataManagementPreview(SyncStatus(false, SyncStatus.State.IDLE, null, 0, null), signedIn = true)
}

@Preview(showBackground = true, widthDp = 390, name = "Data management, signed out")
@Composable
private fun DataManagementSignedOutPreview() {
    DataManagementPreview(SyncStatus(true, SyncStatus.State.IDLE, null, 0, null), signedIn = false)
}
