package com.app.walletiq.feature.transactioneditor

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.walletiq.*
import java.time.LocalDate
import com.app.walletiq.feature.categories.CategoryDraft
import com.app.walletiq.CategoryIconChoices

@Composable
private fun DateInput(value: String, onChange: (String) -> Unit, label: String) {
 val context = androidx.compose.ui.platform.LocalContext.current
 val initial = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
 Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
  OutlinedTextField(value, onChange, label = { Text(label) }, modifier = Modifier.weight(1f), singleLine = true)
  IconButton(onClick = {
   DatePickerDialog(
    context,
    { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day).toString()) },
    initial.year, initial.monthValue - 1, initial.dayOfMonth
   ).show()
  }) {
   LedgerIcon(TrackerGlyph.Calendar, description = "Pick $label")
  }
 }
}

@Composable internal fun AddCategoryDialog(
 categories: List<String>, value: CategoryDraft,
 onEdit: (CategoryDraft) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit
) {
 val (_, original, requireParent, icon, input, parent) = value
 var parentMenu by remember { mutableStateOf(false) }
 val message = value.problem(categories)
 AlertDialog(
  onDismissRequest = onDismiss,
  title = { Text(if (original != null) "Edit category" else if (requireParent) "Add subcategory" else "Add category") },
  text = {
   Column(Modifier.verticalScroll(rememberScrollState())) {
   OutlinedTextField(
    value = input,
    onValueChange = { onEdit(value.copy(input = it)) },
    label = { Text("Category name") },
    singleLine = true,
    isError = message != null,
    supportingText = message?.let { { Text(it) } },
    modifier = Modifier.fillMaxWidth()
   )
   Box {
    TextButton(onClick = { parentMenu = true }) { Text(if (parent.isEmpty()) { if (requireParent) "Choose parent category" else "Top-level category" } else "Under $parent") }
    DropdownMenu(parentMenu, { parentMenu = false }) {
     ((if (requireParent) emptyList() else listOf("")) + categories.filter { " â€º " !in it && it != original }).forEach { option ->
      DropdownMenuItem(text = { Text(option.ifEmpty { "Top-level category" }) }, onClick = { onEdit(value.copy(parent = option)); parentMenu = false })
     }
    }
   }
       CategoryIconChoices(icon) { onEdit(value.copy(icon = it)) }
   }
  },
  confirmButton = {
   TextButton(enabled = value.valid(categories), onClick = onSave) { Text("Save") }
  },
  dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
 )
}

@Composable private fun CategoryPicker(
 selected: String,
 categories: List<String>,
 onAddCategory: () -> Unit,
 onChange: (String) -> Unit
) {
 CategorySelectors(selected, categories, onChange)
 TextButton(onClick = onAddCategory) { Text("Add category or subcategory") }
}
@Composable
private fun AmountInput(value: String, onChange: (String) -> Unit, label: String = "Amount (" + activeCurrency().currencyCode + ")") {
 OutlinedTextField(
  value,
  onChange,
  label = { Text(label) },
  modifier = Modifier.fillMaxWidth(),
  singleLine = true,
  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
 )
}

@Composable
internal fun EntryDialog(
 categories: List<String>,
 onAddCategory: () -> Unit,
 value: Draft,
 onEdit: (Draft) -> Unit,
 onDismiss: () -> Unit,
 onSave: (Boolean) -> Unit
) {
 val (_, amount, category, note, date, income, description) = value
 val validDate = value.validDate
 val cents = value.cents
 val formValid = value.valid
 Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
  Surface(Modifier.fillMaxSize()) {
   Box(Modifier
    .fillMaxSize()
    .safeDrawingPadding()
    .imePadding(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier
     .widthIn(max = 620.dp)
     .fillMaxSize()
     .padding(horizontal = 20.dp)) {
     Row(Modifier
      .fillMaxWidth()
      .padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(if (value.id == null) "New transaction" else "Edit transaction", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
      TextButton(onClick = onDismiss) { Text("Cancel") }
     }
     Column(Modifier
      .weight(1f)
      .verticalScroll(rememberScrollState())
      .padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
       FilterChip(selected = !income, onClick = { onEdit(value.copy(income = false)) }, label = { Text("Expense") })
       FilterChip(selected = income, onClick = { onEdit(value.copy(income = true)) }, label = { Text("Income") })
      }
      OutlinedTextField(
       amount, { onEdit(value.copy(amount = it)) }, label = { Text("Amount") }, prefix = { Text(activeCurrency().symbol) },
       modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.headlineMedium,
       keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
       isError = amount.isNotBlank() && cents == null,
       supportingText = { if (amount.isNotBlank() && cents == null) Text("Enter an amount greater than zero, with up to two decimal places.") }
      )
      DateInput(date, { onEdit(value.copy(date = it)) }, "Transaction date")
      if (!validDate) Text("Enter the date in YYYY-MM-DD format.", color = MaterialTheme.colorScheme.error)
      if (!income) {
       Text("Category", style = MaterialTheme.typography.titleMedium)
       CategoryGrid(category, categories) { onEdit(value.copy(category = it)) }
       CategoryPicker(category, categories, onAddCategory) { onEdit(value.copy(category = it)) }
      }
      OutlinedTextField(description, { onEdit(value.copy(description = it)) }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
      OutlinedTextField(note, { onEdit(value.copy(note = it)) }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
     }
     HorizontalDivider()
     Button(enabled = formValid, onClick = { onSave(false) }, modifier = Modifier
      .fillMaxWidth()
      .padding(top = 10.dp)) { Text("Save transaction") }
     if (value.id == null) TextButton(enabled = formValid, onClick = { onSave(true) }, modifier = Modifier.fillMaxWidth()) { Text("Save and add another") }
     Spacer(Modifier.height(8.dp))
    }
   }
  }
 }

}

@Composable
internal fun DuplicateDialog(value: Draft, back: () -> Unit, save: () -> Unit, discard: () -> Unit) {
 AlertDialog(
  onDismissRequest = back, title = { Text("Possible duplicate") },
  text = {
   Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("A transaction for " + dollars(requireNotNull(value.cents)) + " already exists on " + value.date + ".")
    Text(if (value.id == null) "Discarding clears only this draft." else "Deleting removes the transaction youâ€™re editing.")
    TextButton(enabled = !value.saving, onClick = discard) {
     Text(if (value.id == null) "Delete draft" else "Delete this transaction", color = MaterialTheme.colorScheme.error)
    }
   }
  },
  confirmButton = { Button(enabled = !value.saving, onClick = save) { Text("Save anyway") } },
  dismissButton = { TextButton(enabled = !value.saving, onClick = back) { Text("Back to edit") } }
 )
}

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
  title = { Text(when (income) { null -> "Set monthly budget"; true -> "Recurring income"; false -> "Recurring expense" }) },
  text = {
   Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    AmountInput(value.amount, { onEdit(value.copy(amount = it)) })
    if (income != true) CategoryPicker(value.category, categories, onAddCategory) { onEdit(value.copy(category = it)) }
    if (income != null) {
     OutlinedTextField(value.note, { onEdit(value.copy(note = it)) }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
     DateInput(value.date, { onEdit(value.copy(date = it)) }, "First date")
     DateInput(value.endDate, { onEdit(value.copy(endDate = it)) }, "End date (optional)")
     if (!value.validDates) Text("Enter a valid start date and an end date no earlier than the start.", color = MaterialTheme.colorScheme.error)
     Text("Frequency", style = MaterialTheme.typography.titleSmall)
     FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      val options = if (income) recurringIncomeFrequencies else recurringExpenseFrequencies
      options.forEach { option ->
       FilterChip(selected = value.frequency == option, onClick = { onEdit(value.copy(frequency = option)) }, label = { Text(option) })
      }
     }
    }
    value.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
   }
  },
  confirmButton = { TextButton(enabled = value.valid, onClick = onSave) { Text("Save") } },
  dismissButton = { TextButton(enabled = !value.saving, onClick = onDismiss) { Text("Cancel") } }
 )
}
