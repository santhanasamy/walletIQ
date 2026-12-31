package com.sparkwave.walletatease.feature.main.ledgerswitcher

import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.authentication.LocalSignOut
import com.sparkwave.walletatease.feature.onboarding.IllustratedPager
import com.sparkwave.walletatease.feature.onboarding.OnboardingPage
import com.sparkwave.walletatease.feature.onboarding.OnboardingStyle
import com.sparkwave.walletatease.feature.onboarding.SyncAction

/** The ledger-type pages, in pager order: 0 Personal, 1 Shared, 2 Trip ("Learn more" opens these). */
private val LedgerTypePages = listOf(OnboardingPage.Personal, OnboardingPage.Shared, OnboardingPage.Trip)

/**
 * Full-screen ledger-type guide opened from Switch Ledger V1's "Learn more" links, in the same
 * layout and per-page colours as onboarding. The Shared and Trip pages offer Enable sync while
 * sync is off ([onEnableSync]; disabled while [syncInProgress]) and confirm once it is on; the
 * "Open Settings › Online sync" link calls [onOpenSyncSettings]. Close, Done and system back on the
 * first page all call [onClose].
 */
@Composable
internal fun LedgerTypeInfoScreen(
    onClose: () -> Unit,
    syncEnabled: Boolean,
    onEnableSync: () -> Unit,
    initialPage: Int = 0,
    syncInProgress: Boolean = false,
    onOpenSyncSettings: () -> Unit = {},
    signedIn: Boolean = false,
    style: OnboardingStyle = OnboardingStyle.Figma
) {
    val signOut = LocalSignOut.current
    IllustratedPager(
        pages = LedgerTypePages,
        style = style,
        finishLabel = stringResource(R.string.ledger_info_done),
        onFinish = onClose,
        initialPage = initialPage.coerceIn(0, LedgerTypePages.lastIndex),
        onBackAtStart = onClose,
        sync = SyncAction(
            enabled = syncEnabled,
            inProgress = syncInProgress,
            onEnable = onEnableSync,
            signedIn = signedIn,
            onSignIn = if (!signedIn && signOut != null) { { signOut() } } else null
        ),
        onOpenSyncSettings = onOpenSyncSettings,
        topAction = { colors ->
            IconButton(onClick = onClose) {
                CompositionLocalProvider(LocalContentColor provides colors.title) {
                    AppIcon(AppGlyph.Close, description = stringResource(R.string.common_close))
                }
            }
        }
    )
}

@Preview(showBackground = true, name = "Ledger type info, Shared, sync off", widthDp = 411, heightDp = 891)
@Composable
private fun LedgerTypeInfoSharedPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {
        LedgerTypeInfoScreen(onClose = {}, syncEnabled = false, onEnableSync = {}, initialPage = 1)
    }
}

@Preview(showBackground = true, name = "Ledger type info, Trip, sync on", widthDp = 411, heightDp = 891)
@Composable
private fun LedgerTypeInfoTripPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {
        LedgerTypeInfoScreen(onClose = {}, syncEnabled = true, onEnableSync = {}, initialPage = 2)
    }
}

@Preview(
    showBackground = true, name = "Ledger type info, app theme dark", widthDp = 411, heightDp = 891,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun LedgerTypeInfoAppThemeDarkPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {
        LedgerTypeInfoScreen(
            onClose = {}, syncEnabled = false, onEnableSync = {}, initialPage = 0,
            style = OnboardingStyle.AppTheme
        )
    }
}
