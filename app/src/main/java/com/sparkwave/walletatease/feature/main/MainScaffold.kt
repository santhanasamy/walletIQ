package com.sparkwave.walletatease.feature.main

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.MonthSwitcher
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.home.components.MonthlyBalance
import java.time.YearMonth

private enum class MainTab(val labelRes: Int, val glyph: AppGlyph) {
    Home(R.string.nav_home, AppGlyph.Overview),
    Transactions(R.string.nav_transactions, AppGlyph.History),
    Calendar(R.string.nav_calendar, AppGlyph.Calendar),
    Reports(R.string.nav_reports, AppGlyph.Reports),
    Budget(R.string.nav_budget, AppGlyph.Budget)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScaffold(
    tab: Int,
    onTabChange: (Int) -> Unit,
    onAdd: () -> Unit,
    /** False hides the add button (a viewer of a shared or trip ledger cannot add). */
    showAdd: Boolean = true,
    alerts: Int = 0,
    onAlerts: () -> Unit = {},
    onSettings: (() -> Unit)? = null,
    feedback: SnackbarHostState? = null,
    // Phase 2: Ledger switcher
    ledgers: List<com.sparkwave.walletatease.core.model.LedgerInfo> = emptyList(),
    activeLedger: com.sparkwave.walletatease.core.model.LedgerInfo? = null,
    onLedgerSelect: (String) -> Unit = {},
    showLedgerSwitcher: Boolean = false,
    onShowLedgerSwitcher: () -> Unit = {},
    onDismissLedgerSwitcher: () -> Unit = {},
    syncEnabled: Boolean = false,
    onCreateSharedLedger: () -> Unit = {},
    onCreateTrip: () -> Unit = {},
    currentUid: String = "",
    onOpenDetails: (com.sparkwave.walletatease.core.model.LedgerInfo) -> Unit = {},
    onDeleteLedger: (ledgerId: String) -> Unit = {},
    onLeaveLedger: (ledgerId: String) -> Unit = {},
    content: @Composable (Int, PaddingValues) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        snackbarHost = { if (feedback != null) SnackbarHost(feedback) },
        topBar = {
            TopAppBar(
                title = {
                    // Always show the switcher pill: it is also the entry point for
                    // creating a trip or shared ledger, even when only Personal exists.
                    if (activeLedger != null) {
                        LedgerSwitcherPill(
                            activeLedger = activeLedger,
                            onClick = onShowLedgerSwitcher
                        )
                    } else {
                        // Show a pill-shaped loading placeholder while the ledger loads
                        LedgerPillPlaceholder()
                    }
                },
                actions = {
                    IconButton(onClick = onAlerts) {
                        BadgedBox(badge = { if (alerts > 0) Badge { Text(alerts.toString()) } }) {
                            AppIcon(AppGlyph.Alerts, description = stringResource(R.string.desc_budget_alerts))
                        }
                    }
                    if (onSettings != null) IconButton(onClick = onSettings) {
                        AppIcon(AppGlyph.Settings, description = stringResource(R.string.desc_settings))
                    }
                    Spacer(Modifier.width(12.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = colors.outlineVariant)
                NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                    MainTab.entries.forEachIndexed { index, destination ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { onTabChange(index) },
                            icon = { AppIcon(destination.glyph) },
                            label = { Text(stringResource(destination.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = colors.primaryContainer,
                                selectedIconColor = colors.onPrimaryContainer,
                                selectedTextColor = colors.primary
                            )
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (showAdd) FloatingActionButton(
                onClick = onAdd,
                containerColor = colors.primary,
                contentColor = colors.onPrimary
            ) { AppIcon(AppGlyph.Add, description = stringResource(R.string.desc_add_transaction)) }
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.widthIn(max = 960.dp).fillMaxWidth()) {
                Crossfade(targetState = tab, animationSpec = tween(170), label = "Destination") { destination ->
                    content(destination, padding)
                }
            }
        }

        // Phase 2: Ledger switcher sheet
        if (showLedgerSwitcher && activeLedger != null) {
            LedgerSwitcherSheet(
                ledgers = ledgers,
                activeLedgerId = activeLedger.id,
                syncEnabled = syncEnabled,
                onSelect = onLedgerSelect,
                onDismiss = onDismissLedgerSwitcher,
                onCreateSharedLedger = onCreateSharedLedger,
                onCreateTrip = onCreateTrip,
                sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
                currentUid = currentUid,
                onOpenDetails = onOpenDetails,
                onDeleteLedger = onDeleteLedger,
                onLeaveLedger = onLeaveLedger
            )
        }
    }
}

/**
 * Pill-shaped loading placeholder shown in the TopAppBar title slot while activeLedger is null.
 * Same size as LedgerSwitcherPill, no text, not clickable.
 */
@Composable
private fun LedgerPillPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .testTag("ledger_pill_placeholder")
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // Empty pill, same padding as LedgerSwitcherPill (12 + 6)
        Spacer(Modifier.width(60.dp))
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, name = "Ledger scaffold dark")
@Composable
private fun MainScaffoldPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        MainScaffold(tab = 0, onTabChange = {}, onAdd = {}, alerts = 2, onSettings = {}) { _, insets ->
            Column(Modifier.padding(insets).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                MonthSwitcher(YearMonth.now(), {})
                MonthlyBalance(spent = 164550, earned = 480000, budget = 300000, previousSpending = 152000)
            }
        }
    }
}

@Preview(showBackground = true, name = "Pill placeholder")
@Composable
private fun LedgerPillPlaceholderPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {
        MainScaffold(tab = 0, onTabChange = {}, onAdd = {}, activeLedger = null) { _, _ -> }
    }
}
