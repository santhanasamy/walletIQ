package com.sparkwave.walletatease.core.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/** One item of [SegmentedTabs]: its label and the glyph that shows what the tab holds. */
internal data class SegmentedTab(val label: String, val glyph: AppGlyph)

/**
 * The app's tab bar: a full-width segmented row where every item carries an icon and a label.
 * New Transaction, Manage categories, Recurring payments and Switch ledger all use it.
 */
@Composable
internal fun SegmentedTabs(
    tabs: List<SegmentedTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, tab ->
            SegmentedButton(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                icon = { AppIcon(tab.glyph, modifier = Modifier.size(18.dp), description = null) }
            ) {
                Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun SegmentedTabsPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SegmentedTabs(
            tabs = listOf(SegmentedTab("Shared (2)", AppGlyph.People), SegmentedTab("Trips (1)", AppGlyph.Suitcase)),
            selectedIndex = 0,
            onSelect = {}
        )
    }
}
