package com.sparkwave.walletatease.feature.settings.recurring

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.core.model.recurringExpenseFrequencies
import com.sparkwave.walletatease.core.model.recurringIncomeFrequencies
import com.sparkwave.walletatease.core.ui.asString
import com.sparkwave.walletatease.core.ui.components.BottomAction
import com.sparkwave.walletatease.core.ui.components.BottomActionBar
import com.sparkwave.walletatease.feature.categories.components.filterCategories
import com.sparkwave.walletatease.feature.transactioneditor.AmountInput
import com.sparkwave.walletatease.feature.transactioneditor.CategoryPicker
import com.sparkwave.walletatease.feature.transactioneditor.DateInput
import com.sparkwave.walletatease.feature.transactioneditor.PlanDraft
import com.sparkwave.walletatease.feature.transactioneditor.frequencyLabel
import androidx.compose.ui.res.integerResource
import com.sparkwave.walletatease.core.designsystem.limitInput

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RecurringEditorScreen(
    value: PlanDraft,
    categories: List<String>,
    onAddCategory: () -> Unit,
    onAddSubcategory: () -> Unit,
    onEdit: (PlanDraft) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val income = value.income ?: false
    val isNew = value.rule == null
    val titleRes = when {
        isNew && income -> R.string.recurring_new_income_title
        isNew && !income -> R.string.recurring_new_expense_title
        !isNew && income -> R.string.recurring_edit_income_title
        else -> R.string.recurring_edit_expense_title
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { TopBarTitle(stringResource(titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            BottomActionBar(
                primary = BottomAction(stringResource(R.string.common_save), onSave, value.valid, "recurring-save"),
                cancel = BottomAction(stringResource(R.string.common_cancel), onDismiss, !value.saving)
            )
        }
    ) { insets ->
        ScreenContent(insets) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AmountInput(value.amount, { onEdit(value.copy(amount = it)) })
                val descriptionLimit = integerResource(R.integer.limit_input_description)

                OutlinedTextField(
                    value = value.note,
                    onValueChange = { onEdit(value.copy(note = it.limitInput(descriptionLimit))) },
                    label = { Text(stringResource(R.string.plan_description)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                DateInput(value.date, { onEdit(value.copy(date = it)) }, stringResource(R.string.plan_first_date))
                DateInput(value.endDate, { onEdit(value.copy(endDate = it)) }, stringResource(R.string.plan_end_date_optional))

                if (!value.validDates) {
                    Text(stringResource(R.string.plan_date_error), color = MaterialTheme.colorScheme.error)
                }

                Text(stringResource(R.string.plan_frequency), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val options = if (income) recurringIncomeFrequencies else recurringExpenseFrequencies
                    options.forEach { option ->
                        FilterChip(
                            selected = value.frequency == option,
                            onClick = { onEdit(value.copy(frequency = option)) },
                            label = { Text(frequencyLabel(option)) }
                        )
                    }
                }

                if (income) {
                    Text(stringResource(R.string.editor_income_type), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categoryCatalog.incomeTypes.forEach { incomeType ->
                            FilterChip(
                                selected = value.category == incomeType,
                                onClick = { onEdit(value.copy(category = incomeType)) },
                                label = { Text(incomeType) }
                            )
                        }
                    }
                } else {
                    var categorySearch by rememberSaveable { mutableStateOf("") }
                    CategoryPicker(
                        selected = value.category,
                        categories = filterCategories(categories, categorySearch),
                        onAddCategory = onAddCategory,
                        onAddSubcategory = onAddSubcategory,
                        onChange = { onEdit(value.copy(category = it)) },
                        searchQuery = categorySearch,
                        onSearchQueryChange = { categorySearch = it }
                    )
                }

                // Show info card for editing existing rules
                if (!isNew && value.postedCount > 0) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                pluralStringResource(R.plurals.recurring_posted_count, value.postedCount, value.postedCount),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                stringResource(R.string.recurring_edit_info),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (value.scheduleChanged) {
                                Text(
                                    stringResource(R.string.recurring_schedule_change_info),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    pluralStringResource(R.plurals.recurring_update_posted, value.postedCount, value.postedCount),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = value.updatePosted,
                                    onCheckedChange = { onEdit(value.copy(updatePosted = it)) },
                                    enabled = !value.saving,
                                    modifier = Modifier.testTag("update-posted-switch")
                                )
                            }
                        }
                    }
                }

                value.error?.let {
                    Text(it.asString(), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1200, name = "New recurring expense")
@Composable
private fun RecurringEditorNewPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        RecurringEditorScreen(
            value = PlanDraft(rule = null, income = false, category = "Housing", amount = "1450.00", note = "Rent", frequency = "Monthly"),
            categories = defaultCategories,
            onAddCategory = {}, onAddSubcategory = {}, onEdit = {}, onDismiss = {}, onSave = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1200, name = "Edit recurring expense with posted")
@Composable
private fun RecurringEditorEditPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        RecurringEditorScreen(
            value = PlanDraft(
                rule = com.sparkwave.walletatease.RecurringRule("00000000-0000-0000-0000-000000000010", 145000, "Housing", "Rent", "2026-01-01", "Monthly", true, null, false),
                income = false,
                category = "Housing",
                amount = "1450.00",
                note = "Rent",
                frequency = "Monthly",
                postedCount = 12
            ),
            categories = defaultCategories,
            onAddCategory = {}, onAddSubcategory = {}, onEdit = {}, onDismiss = {}, onSave = {}
        )
    }
}
