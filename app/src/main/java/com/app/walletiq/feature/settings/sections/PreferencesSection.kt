package com.app.walletiq.feature.settings.sections

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.model.defaultCategory
import com.app.walletiq.core.model.pickableCategories
import com.app.walletiq.core.ui.activeCurrency
import com.app.walletiq.core.ui.currencyCodes
import com.app.walletiq.core.ui.components.SettingsRow
import com.app.walletiq.core.ui.components.SettingsRowGroup
import com.app.walletiq.feature.categories.LocalSettings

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
                    value = currency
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
                    title = stringResource(R.string.settings_default_category_label),
                    onClick = { categoryDialog = true },
                    glyph = AppGlyph.Category,
                    value = category,
                    enabled = pickable.isNotEmpty()
                )
            }
        )
    )
    Text(
        stringResource(R.string.settings_currency_notice),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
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

    Text(stringResource(R.string.settings_budget_threshold))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(70, 80, 90, 100).forEach { percent ->
            FilterChip(threshold == percent, { onThreshold(percent) }, { Text("$percent%") })
        }
    }

    SettingsRowGroup(
        rows = listOf(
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
                    glyph = AppGlyph.Calendar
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
            }
        )
    )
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
