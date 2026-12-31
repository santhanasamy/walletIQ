package com.sparkwave.walletatease.feature.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.model.defaultCategory
import com.sparkwave.walletatease.core.model.pickableCategories
import com.sparkwave.walletatease.core.ui.activeCurrency
import com.sparkwave.walletatease.core.ui.currencyCodes
import com.sparkwave.walletatease.core.ui.components.SettingsRow
import com.sparkwave.walletatease.core.ui.components.SettingsRowGroup
import com.sparkwave.walletatease.feature.categories.LocalSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreferencesSection(
    categories: List<String>,
    threshold: Int,
    onThreshold: (Int) -> Unit,
    onBudgets: () -> Unit,
    onCategories: () -> Unit,
    onRecurring: () -> Unit,
    onReminders: () -> Unit,
    onConnectedAccounts: () -> Unit = {}
) {
    val vm = LocalSettings.current ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    var currencyDialog by rememberSaveable { mutableStateOf(false) }
    var categoryDialog by rememberSaveable { mutableStateOf(false) }
    val currency = activeCurrency().currencyCode
    val pickable = pickableCategories(categories)
    val category = defaultCategory(state.preferred, pickable)

    SettingsRowGroup(
        rows = listOf(
            {
                SettingsRow(
                    title = stringResource(R.string.settings_display_currency_label),
                    onClick = { currencyDialog = true },
                    glyph = AppGlyph.Currency,
                    value = currency,
                    supporting = stringResource(R.string.settings_currency_notice)
                )
            },
            {
                SettingsRow(
                    title = stringResource(R.string.settings_manage_categories),
                    onClick = onCategories,
                    glyph = AppGlyph.Grid
                )
            },
            {
                SettingsRow(
                    title = stringResource(R.string.ledger_manage_budgets),
                    onClick = onBudgets,
                    glyph = AppGlyph.Budget
                )
            },
            {
                SettingsRow(
                    title = stringResource(R.string.ledger_recurring_payments),
                    onClick = onRecurring,
                    glyph = AppGlyph.Repeat
                )
            },
            {
                SettingsRow(
                    title = stringResource(R.string.ledger_location_reminders),
                    onClick = onReminders,
                    glyph = AppGlyph.Location
                )
            },
            {
                SettingsRow(
                    title = stringResource(R.string.collab_title),
                    onClick = onConnectedAccounts,
                    glyph = AppGlyph.Person
                )
            },
            {
                SettingsRow(
                    title = stringResource(R.string.settings_default_category_label),
                    onClick = { categoryDialog = true },
                    glyph = AppGlyph.Category,
                    value = category,
                    enabled = pickable.isNotEmpty()
                )
            },
            // Budget alert threshold closes the section: a settings row with its chips underneath.
            { BudgetThresholdRow(threshold, onThreshold) }
        )
    )

    if (currencyDialog) SelectionDialog(
        title = stringResource(R.string.settings_select_currency),
        options = currencyCodes,
        selected = currency,
        label = { it },
        onSelect = { code -> vm.update { copy(currency = code) }; currencyDialog = false },
        onDismiss = { currencyDialog = false }
    )
    if (categoryDialog) SelectionDialog(
        title = stringResource(R.string.settings_select_category),
        options = pickable,
        selected = category,
        label = { it },
        onSelect = { value -> vm.update { copy(preferred = value) }; categoryDialog = false },
        onDismiss = { categoryDialog = false }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetThresholdRow(threshold: Int, onThreshold: (Int) -> Unit) {
    Column {
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_budget_threshold)) },
            leadingContent = {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    AppIcon(AppGlyph.Alerts, description = null)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
        // Chips line up with the bell icon (ListItem's 16dp inset), like the currency note.
        FlowRow(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(70, 80, 90, 100).forEach { percent ->
                FilterChip(threshold == percent, { onThreshold(percent) }, { Text("$percent%") })
            }
        }
    }
}

/** Radio list in a dialog; tapping an option selects it and closes. */
@Composable
internal fun <T> SelectionDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(options) { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(label(option), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}
