package com.app.walletiq.feature.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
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
    onReminders: () -> Unit
) {
    val vm = LocalSettings.current ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    var currencyMenu by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    val defaultCategory = state.preferred
    val currency = activeCurrency().currencyCode
    val categoryLabel = defaultCategory.takeIf { it in categories }
        .orEmpty().ifEmpty { stringResource(R.string.settings_first_available) }

    OutlinedTextField(state.name, { value ->
        vm.update { copy(name = value.take(40)) }
    }, label = { Text(stringResource(R.string.settings_your_name)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)

    Box {
        SettingsRow(
            title = stringResource(R.string.settings_display_currency_label),
            onClick = { currencyMenu = true },
            glyph = AppGlyph.Currency,
            value = currency,
            showChevron = false
        )
        DropdownMenu(currencyMenu, { currencyMenu = false }) {
            currencyCodes.forEach { code ->
                DropdownMenuItem(text = { Text(code) }, onClick = {
                    vm.update { copy(currency = code) }
                    currencyMenu = false
                })
            }
        }
    }
    Text(
        stringResource(R.string.settings_currency_notice),
        style = MaterialTheme.typography.bodySmall
    )

    Box {
        SettingsRow(
            title = stringResource(R.string.settings_default_category_label),
            onClick = { categoryMenu = true },
            glyph = AppGlyph.Category,
            value = categoryLabel,
            enabled = categories.isNotEmpty(),
            showChevron = false
        )
        DropdownMenu(categoryMenu, { categoryMenu = false }) {
            (listOf("") + categories).forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.ifEmpty { stringResource(R.string.settings_first_available) }) },
                    onClick = {
                        vm.update { copy(preferred = category) }
                        categoryMenu = false
                    })
            }
        }
    }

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
                    title = stringResource(R.string.ledger_category_management),
                    onClick = onCategories,
                    glyph = AppGlyph.Category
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
            }
        )
    )
}
