package com.sparkwave.walletatease.feature.settings.categories.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.SegmentedTab
import com.sparkwave.walletatease.core.ui.components.SegmentedTabs

@Composable
internal fun ExpenseIncomeToggle(
    showIncome: Boolean,
    onToggle: (Boolean) -> Unit
) {
    SegmentedTabs(
        tabs = listOf(
            SegmentedTab(stringResource(R.string.category_manage_expense), AppGlyph.Outflow),
            SegmentedTab(stringResource(R.string.category_manage_income), AppGlyph.Inflow)
        ),
        selectedIndex = if (showIncome) 1 else 0,
        onSelect = { onToggle(it == 1) }
    )
}
