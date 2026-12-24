package com.app.walletiq.feature.transactioneditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Modifier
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanDialog(
 value: PlanDraft,
 categories: List<String>,
 onAddCategory: () -> Unit,
 onEdit: (PlanDraft) -> Unit,
 onDismiss: () -> Unit,
 onSave: () -> Unit
) {
 val income = value.income
 AlertDialog(
  onDismissRequest = onDismiss,
  title = { Text(stringResource(when (income) { null -> R.string.plan_set_monthly_budget; true -> R.string.plan_recurring_income; false -> R.string.plan_recurring_expense })) },
  text = {
   Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    AmountInput(value.amount, { onEdit(value.copy(amount = it)) })
    if (income != true) CategoryPicker(value.category, categories, onAddCategory) { onEdit(value.copy(category = it)) }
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
    value.error?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
   }
  },
  confirmButton = { TextButton(enabled = value.valid, onClick = onSave) { Text(stringResource(R.string.common_save)) } },
  dismissButton = { TextButton(enabled = !value.saving, onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
 )
}

@Preview(showBackground = true, widthDp = 390, name = "Recurring expense")
@Composable
private fun PlanDialogPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  PlanDialog(
   value = PlanDraft(rule = null, income = false, category = "Housing", amount = "1450.00", note = "Rent", frequency = "Monthly"),
   categories = defaultCategories,
   onAddCategory = {}, onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}

@Preview(showBackground = true, widthDp = 390, name = "Monthly budget")
@Composable
private fun PlanDialogBudgetPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  PlanDialog(
   value = PlanDraft(rule = null, income = null, category = "Groceries", amount = "450.00"),
   categories = defaultCategories,
   onAddCategory = {}, onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}
