package com.sparkwave.walletatease.feature.accountlink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.data.account.LinkNoticeKind
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/** Test tags for the account-link notice. */
internal object AccountLinkNoticeTags {
    const val SCREEN = "account_link_notice"
    const val TURN_ON = "account_link_turn_on"
    const val GOT_IT = "account_link_got_it"
    const val SIGNED_OUT = "account_link_signed_out"
}

/**
 * S1, the one-time account-link notice: which account the Personal ledger is linked to, what goes
 * to the cloud and what stays on this phone. It never says "synced"; the first-sync confirmation
 * does, after a real sync. With sync off and a Firebase user it also offers "Turn on sync".
 *
 * @param account the masked email, or the provider fallback ("your Google account").
 * @param signedIn a Firebase user is present; without one (passcode session) the button is hidden.
 */
@Composable
internal fun AccountLinkNoticeScreen(
    account: String,
    kind: LinkNoticeKind,
    syncEnabled: Boolean,
    signedIn: Boolean,
    onGotIt: () -> Unit,
    onTurnOnSync: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val showTurnOn = !syncEnabled && signedIn

    Box(
        Modifier.fillMaxSize().background(colors.background).statusBarsPadding().testTag(AccountLinkNoticeTags.SCREEN),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            ScreenContent(WindowInsets.navigationBars.asPaddingValues(), bottomSpacing = 24.dp) {
                CompositionLocalProvider(LocalContentColor provides colors.primary) {
                    AppIcon(AppGlyph.Cloud, Modifier.padding(top = 24.dp).size(40.dp))
                }
                Text(
                    stringResource(
                        when (kind) {
                            LinkNoticeKind.Bind -> R.string.account_link_title
                            LinkNoticeKind.Rebind -> R.string.account_link_title_rebind
                            LinkNoticeKind.Move -> R.string.account_link_title_move
                        },
                        account
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(stringResource(R.string.account_link_owner), style = MaterialTheme.typography.bodyLarge)
                if (kind == LinkNoticeKind.Rebind) {
                    Text(stringResource(R.string.account_link_rebind_note), style = MaterialTheme.typography.bodyLarge)
                }
                NoticeItem(AppGlyph.Cloud, stringResource(R.string.account_link_syncs_title), stringResource(R.string.account_link_syncs_body))
                NoticeItem(AppGlyph.Mobile, stringResource(R.string.account_link_device_title), stringResource(R.string.account_link_device_body))
                Text(
                    stringResource(if (syncEnabled) R.string.account_link_sync_on else R.string.account_link_sync_off),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                if (!signedIn) {
                    // Passcode or offline session: enabling sync would fail as "Not signed in".
                    Text(
                        stringResource(R.string.account_sync_signed_out, account),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.testTag(AccountLinkNoticeTags.SIGNED_OUT)
                    )
                }
                if (showTurnOn) {
                    Button(onClick = onTurnOnSync, modifier = Modifier.fillMaxWidth().testTag(AccountLinkNoticeTags.TURN_ON)) {
                        Text(stringResource(R.string.account_link_turn_on))
                    }
                    OutlinedButton(onClick = onGotIt, modifier = Modifier.fillMaxWidth().testTag(AccountLinkNoticeTags.GOT_IT)) {
                        Text(stringResource(R.string.account_link_got_it))
                    }
                } else {
                    Button(onClick = onGotIt, modifier = Modifier.fillMaxWidth().testTag(AccountLinkNoticeTags.GOT_IT)) {
                        Text(stringResource(R.string.account_link_got_it))
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeItem(glyph: AppGlyph, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
            AppIcon(glyph, Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760, name = "Account link, sync off")
@Composable
private fun AccountLinkNoticeSyncOffPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        AccountLinkNoticeScreen("sa•••@gmail.com", LinkNoticeKind.Bind, syncEnabled = false, signedIn = true, onGotIt = {}, onTurnOnSync = {})
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760, name = "Account link, sync on")
@Composable
private fun AccountLinkNoticeSyncOnPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        AccountLinkNoticeScreen("sa•••@gmail.com", LinkNoticeKind.Bind, syncEnabled = true, signedIn = true, onGotIt = {}, onTurnOnSync = {})
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760, name = "Account link, signed out")
@Composable
private fun AccountLinkNoticeSignedOutPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        AccountLinkNoticeScreen("your Google account", LinkNoticeKind.Bind, syncEnabled = false, signedIn = false, onGotIt = {}, onTurnOnSync = {})
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760, name = "Account link, rebind")
@Composable
private fun AccountLinkNoticeRebindPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        AccountLinkNoticeScreen("sa•••@gmail.com", LinkNoticeKind.Rebind, syncEnabled = true, signedIn = true, onGotIt = {}, onTurnOnSync = {})
    }
}
