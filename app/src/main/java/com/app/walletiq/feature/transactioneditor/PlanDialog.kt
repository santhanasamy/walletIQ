package com.app.walletiq.feature.transactioneditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.core.ui.asString
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.model.defaultCategories
import com.app.walletiq.core.model.recurringIncomeFrequencies
import com.app.walletiq.core.model.recurringExpenseFrequencies
import com.app.walletiq.feature.categories.components.CategoryBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanDialog(
 value: PlanDraft,
 categories: List<String>,
 onAddCategory: () -> Unit,
 onAddSubcategory: () -> Unit,
 onEdit: (PlanDraft) -> Unit,
 onDismiss: () -> Unit,
 onSave: () -> Unit,
 onRemove: () -> Unit = {}
) {
 val income = value.income
 AlertDialog(
  onDismissRequest = onDismiss,
  title = { Text(stringResource(when (income) { null -> R.string.plan_set_monthly_budget; true -> R.string.plan_recurring_income; false -> R.string.plan_recurring_expense })) },
  text = {
   Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (income == null) {
     Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      CategoryBadge(value.category)
      Text(value.category, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("budget-dialog-category"))
     }
    }
    AmountInput(value.amount, { onEdit(value.copy(amount = it)) })
    if (income == null) {
     Text(stringResource(R.string.plan_budget_applies_monthly), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (income != null) {
     OutlinedTextField(value.note, { onEdit(value.copy(note = it)) }, label = { Text(stringResource(R.string.plan_description)) }, modifier = Modifier.fillMaxWidth())
     DateInput(value.date, { onEdit(value.copy(date = it)) }, stringResource(R.string.plan_first_date))
     DateInput(value.endDate, { onEdit(value.copy(endDate = it)) }, stringResource(R.string.plan_end_date_optional))
     if (!value.validDates) Text(stringResource(R.string.plan_date_error), color = MaterialTheme.colorScheme.error)
     Text(stringResource(R.string.plan_frequency), style = MaterialTheme.typography.titleSmall)
     FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      val options = if (income) recurringIncomeFrequencies else recurringExpenseFrequencies
      options.forEach { option ->
       FilterChip(selected = value.frequency == option, onClick = { onEdit(value.copy(frequency = option)) }, label = { Text(frequencyLabel(option)) })
      }
     }
    }
    if (income != null && income != true) CategoryPicker(value.category, categories, onAddCategory, onAddSubcategory) { onEdit(value.copy(category = it)) }
    value.error?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
   }
  },
  confirmButton = { TextButton(enabled = value.valid, onClick = onSave) { Text(stringResource(R.string.common_save)) } },
  dismissButton = {
   Row {
    if (income == null && value.existing != null) {
     TextButton(enabled = !value.saving, onClick = onRemove, modifier = Modifier.testTag("budget-remove")) {
      Text(stringResource(R.string.plan_remove_budget), color = MaterialTheme.colorScheme.error)
     }
    }
    TextButton(enabled = !value.saving, onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
   }
  }
 )
}

@Preview(showBackground = true, widthDp = 390, name = "Recurring expense")
@Composable
private fun PlanDialogPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  PlanDialog(
   value = PlanDraft(rule = null, income = false, category = "Housing", amount = "1450.00", note = "Rent", frequency = "Monthly"),
   categories = defaultCategories,
   onAddCategory = {}, onAddSubcategory = {}, onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}

@Preview(showBackground = true, widthDp = 390, name = "Monthly budget (new)")
@Composable
private fun PlanDialogBudgetNewPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  PlanDialog(
   value = PlanDraft(rule = null, income = null, category = "Groceries", amount = "450.00", existing = null),
   categories = defaultCategories,
   onAddCategory = {}, onAddSubcategory = {}, onEdit = {}, onDismiss = {}, onSave = {}, onRemove = {}
  )
 }
}

@Preview(showBackground = true, widthDp = 390, name = "Monthly budget (edit with Remove)")
@Composable
private fun PlanDialogBudgetEditPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  PlanDialog(
   value = PlanDraft(rule = null, income = null, category = "Utilities › Electric", amount = "150.00", existing = 15000L),
   categories = defaultCategories,
   onAddCategory = {}, onAddSubcategory = {}, onEdit = {}, onDismiss = {}, onSave = {}, onRemove = {}
  )
 }
}
