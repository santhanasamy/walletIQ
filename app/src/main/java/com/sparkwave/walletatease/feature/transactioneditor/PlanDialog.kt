package com.sparkwave.walletatease.feature.transactioneditor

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.ui.asString
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.core.model.recurringIncomeFrequencies
import com.sparkwave.walletatease.core.model.recurringExpenseFrequencies
import com.sparkwave.walletatease.feature.categories.components.CategoryBadge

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
 // PlanDialog is now budget-only; recurring rules use RecurringEditorScreen
 if (value.income != null) return
 val tripTotal = value.category == com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET
 AlertDialog(
  onDismissRequest = onDismiss,
  title = { Text(stringResource(if (tripTotal) R.string.trip_budget_title else R.string.plan_set_monthly_budget)) },
  text = {
   Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (!tripTotal) {
     Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      CategoryBadge(value.category)
      Text(value.category, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag("budget-dialog-category"))
     }
    }
    AmountInput(value.amount, { onEdit(value.copy(amount = it)) })
    Text(stringResource(if (tripTotal) R.string.trip_budget_hint else R.string.plan_budget_applies_monthly), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    value.error?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
   }
  },
  confirmButton = { TextButton(enabled = value.valid, onClick = onSave) { Text(stringResource(R.string.common_save)) } },
  dismissButton = {
   Row {
    if (value.existing != null) {
     TextButton(enabled = !value.saving, onClick = onRemove, modifier = Modifier.testTag("budget-remove")) {
      Text(stringResource(R.string.plan_remove_budget), color = MaterialTheme.colorScheme.error)
     }
    }
    TextButton(enabled = !value.saving, onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
   }
  }
 )
}

@Preview(showBackground = true, widthDp = 390, name = "Monthly budget (new)")
@Composable
private fun PlanDialogBudgetNewPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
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
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  PlanDialog(
   value = PlanDraft(rule = null, income = null, category = "Utilities › Electric", amount = "150.00", existing = 15000L),
   categories = defaultCategories,
   onAddCategory = {}, onAddSubcategory = {}, onEdit = {}, onDismiss = {}, onSave = {}, onRemove = {}
  )
 }
}
