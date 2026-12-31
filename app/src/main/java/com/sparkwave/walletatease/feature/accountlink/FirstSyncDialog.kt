package com.sparkwave.walletatease.feature.accountlink

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/** Test tags for the first-sync confirmation. */
internal object FirstSyncDialogTags {
    const val DIALOG = "account_first_sync"
    const val OK = "account_first_sync_ok"
}

/**
 * S4, shown once per account after the Personal ledger's first successful sync. Back or a tap
 * outside counts as "OK" by default: it is information only, so it doesn't come back.
 */
@Composable
internal fun FirstSyncDialog(account: String, onOk: () -> Unit, onDismiss: () -> Unit = onOk) {
    AlertDialog(
        modifier = Modifier.testTag(FirstSyncDialogTags.DIALOG),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_first_sync_title)) },
        text = { Text(stringResource(R.string.account_first_sync_body, account)) },
        confirmButton = {
            TextButton(onClick = onOk, modifier = Modifier.testTag(FirstSyncDialogTags.OK)) {
                Text(stringResource(R.string.account_first_sync_ok))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun FirstSyncDialogPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        FirstSyncDialog("sa•••@gmail.com", onOk = {})
    }
}
