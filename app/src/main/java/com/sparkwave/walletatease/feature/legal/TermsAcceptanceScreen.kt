package com.sparkwave.walletatease.feature.legal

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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/**
 * One-time gate shown after unlock until the account accepts the current legal documents.
 * Continue stays disabled until the agree row is checked; Sign out locks the app instead.
 */
@Composable
internal fun TermsAcceptanceScreen(
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onAccept: () -> Unit,
    onSignOut: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var agreed by rememberSaveable { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().background(colors.background).statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            ScreenContent(WindowInsets.navigationBars.asPaddingValues(), bottomSpacing = 24.dp) {
                CompositionLocalProvider(LocalContentColor provides colors.primary) {
                    AppIcon(AppGlyph.Lock, Modifier.padding(top = 24.dp).size(40.dp))
                }
                Text(
                    stringResource(R.string.terms_gate_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(stringResource(R.string.terms_gate_summary), style = MaterialTheme.typography.bodyLarge)
                Column {
                    TextButton(onClick = onOpenTerms) { Text(stringResource(R.string.legal_terms_title)) }
                    TextButton(onClick = onOpenPrivacy) { Text(stringResource(R.string.legal_privacy_title)) }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = agreed, role = Role.Checkbox, onValueChange = { agreed = it })
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // The whole row toggles, so the checkbox itself takes no clicks.
                    Checkbox(checked = agreed, onCheckedChange = null)
                    Text(stringResource(R.string.terms_gate_agree), style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onAccept, enabled = agreed, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.terms_gate_continue))
                }
                TextButton(onClick = onSignOut, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.settings_sign_out))
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760)
@Composable
private fun TermsAcceptanceScreenPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TermsAcceptanceScreen(onOpenPrivacy = {}, onOpenTerms = {}, onAccept = {}, onSignOut = {})
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760)
@Composable
private fun TermsAcceptanceScreenDarkPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        TermsAcceptanceScreen(onOpenPrivacy = {}, onOpenTerms = {}, onAccept = {}, onSignOut = {})
    }
}
