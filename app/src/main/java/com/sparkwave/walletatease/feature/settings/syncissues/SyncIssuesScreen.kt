package com.sparkwave.walletatease.feature.settings.syncissues

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason

/**
 * Couldn't sync page body (Settings page 8). Hosted inside the Settings [com.sparkwave.walletatease.core.designsystem.ScreenContent];
 * "Retry all" sits in the Settings bottom bar. Both Discard actions ask for confirmation first.
 */
@Composable
internal fun SyncIssuesScreen(
    groups: List<Pair<String, List<QuarantineItem>>>,
    onRetry: (QuarantineItem) -> Unit,
    onDiscard: (QuarantineItem) -> Unit,
    onDiscardAll: (ledgerId: String) -> Unit
) {
    // Pending Discard confirm, kept across rotation: the ledger, plus the row (null collection = Discard all).
    var pendingLedger by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCollection by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRow by rememberSaveable { mutableStateOf<String?>(null) }
    fun ask(ledgerId: String, item: QuarantineItem?) {
        pendingLedger = ledgerId
        pendingCollection = item?.entry?.collection
        pendingRow = item?.entry?.rowId
    }
    fun dismiss() {
        pendingLedger = null
        pendingCollection = null
        pendingRow = null
    }

    if (groups.isEmpty()) {
        PanelCard {
            Text(
                stringResource(R.string.sync_issues_empty),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("sync-issues-empty")
            )
        }
    }
    groups.forEach { (ledgerName, items) ->
        val ledgerId = items.first().entry.ledgerId
        PanelCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle(ledgerName.ifBlank { stringResource(R.string.sync_issues_unknown_ledger) })
                }
                TextButton(onClick = { ask(ledgerId, null) }) {
                    Text(stringResource(R.string.sync_issues_discard_all), color = MaterialTheme.colorScheme.error)
                }
            }
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider()
                SyncIssueRow(item, onRetry = { onRetry(item) }, onDiscard = { ask(ledgerId, item) })
            }
        }
    }

    pendingLedger?.let { ledgerId ->
        val all = pendingCollection == null
        // The row may have left the list (a sync released it) while the dialog was open.
        val item = groups.flatMap { it.second }.firstOrNull {
            it.entry.ledgerId == ledgerId && it.entry.collection == pendingCollection && it.entry.rowId == pendingRow
        }
        AlertDialog(
            onDismissRequest = ::dismiss,
            text = {
                Text(stringResource(if (all) R.string.sync_issues_discard_all_confirm else R.string.sync_issues_discard_confirm))
            },
            confirmButton = {
                TextButton(onClick = {
                    dismiss()
                    if (all) onDiscardAll(ledgerId) else item?.let(onDiscard)
                }) {
                    Text(
                        stringResource(if (all) R.string.sync_issues_discard_all else R.string.sync_issues_discard),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = ::dismiss) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

@Composable
private fun SyncIssueRow(item: QuarantineItem, onRetry: () -> Unit, onDiscard: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            issueLine(
                type = issueTypeRes(item.entry.collection)?.let { stringResource(it) },
                title = item.title,
                fallback = stringResource(R.string.sync_issues_unknown_item)
            ),
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            stringResource(reasonText(item.entry.reason)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDiscard) {
                Text(stringResource(R.string.sync_issues_discard), color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = onRetry) { Text(stringResource(R.string.sync_issues_retry)) }
        }
    }
}

/** Label for the kind of row (Entry, Budget, …), or null for an unknown collection. */
internal fun issueTypeRes(collection: String): Int? = when (collection) {
    "entries" -> R.string.sync_issues_type_entry
    "budgets" -> R.string.sync_issues_type_budget
    "recurring" -> R.string.sync_issues_type_recurring
    "categories" -> R.string.sync_issues_type_category
    "members" -> R.string.sync_issues_type_member
    "settlements" -> R.string.sync_issues_type_settlement
    "ledgers" -> R.string.sync_issues_type_ledger
    else -> null
}

/** "<type> · <title>", with [fallback] for a blank title (the row is gone). */
internal fun issueLine(type: String?, title: String, fallback: String): String {
    val text = title.ifBlank { fallback }
    return if (type == null) text else "$type · $text"
}

private fun reasonText(reason: QuarantineReason): Int = when (reason) {
    QuarantineReason.PERMISSION_DENIED -> R.string.sync_issues_reason_permission_denied
    QuarantineReason.INVALID -> R.string.sync_issues_reason_invalid
    QuarantineReason.VIEWER -> R.string.sync_issues_reason_viewer
    QuarantineReason.REMOVED -> R.string.sync_issues_reason_removed
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun SyncIssuesScreenPreview() {
    fun item(ledgerId: String, rowId: String, reason: QuarantineReason, title: String, ledger: String) =
        QuarantineItem(QuarantineEntry(ledgerId, "entries", rowId, 1, reason, null, 0), title, ledger)
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SyncIssuesScreen(
                groups = listOf(
                    "Home" to listOf(
                        item("L1", "e1", QuarantineReason.PERMISSION_DENIED, "Groceries · $ 12.50", "Home"),
                        item("L1", "e2", QuarantineReason.INVALID, "", "Home")
                    ),
                    "Paris trip" to listOf(item("L2", "e3", QuarantineReason.VIEWER, "Eat Out · $ 40.00", "Paris trip"))
                ),
                onRetry = {},
                onDiscard = {},
                onDiscardAll = {}
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun SyncIssuesScreenEmptyPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp)) {
            SyncIssuesScreen(groups = emptyList(), onRetry = {}, onDiscard = {}, onDiscardAll = {})
        }
    }
}
