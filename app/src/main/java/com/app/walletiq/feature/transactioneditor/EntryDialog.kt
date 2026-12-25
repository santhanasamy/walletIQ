package com.app.walletiq.feature.transactioneditor

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.walletiq.R
import com.app.walletiq.feature.categories.components.CategoryGrid
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.ui.activeCurrency
import com.app.walletiq.core.model.defaultCategories
import java.time.LocalDate

@Composable
internal fun EntryDialog(
 categories: List<String>,
 onAddCategory: () -> Unit,
 onAddSubcategory: () -> Unit,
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
      Text(stringResource(if (value.id == null) R.string.editor_new_transaction else R.string.editor_edit_transaction), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
     }
     Column(Modifier
      .weight(1f)
      .verticalScroll(rememberScrollState())
      .padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
       FilterChip(selected = !income, onClick = { onEdit(value.copy(income = false)) }, label = { Text(stringResource(R.string.editor_expense)) })
       FilterChip(selected = income, onClick = { onEdit(value.copy(income = true)) }, label = { Text(stringResource(R.string.editor_income)) })
      }
      OutlinedTextField(
       amount, { onEdit(value.copy(amount = it)) }, label = { Text(stringResource(R.string.editor_amount)) }, prefix = { Text(activeCurrency().symbol) },
       modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.headlineMedium,
       keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
       isError = amount.isNotBlank() && cents == null,
       supportingText = { if (amount.isNotBlank() && cents == null) Text(stringResource(R.string.editor_amount_error)) }
      )
      DateInput(date, { onEdit(value.copy(date = it)) }, stringResource(R.string.editor_transaction_date))
      if (!validDate) Text(stringResource(R.string.editor_date_format_error), color = MaterialTheme.colorScheme.error)
      OutlinedTextField(description, { onEdit(value.copy(description = it)) }, label = { Text(stringResource(R.string.editor_description_optional)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
      OutlinedTextField(note, { onEdit(value.copy(note = it)) }, label = { Text(stringResource(R.string.editor_notes_optional)) }, modifier = Modifier.fillMaxWidth())
      if (!income) {
       Text(stringResource(R.string.editor_category), style = MaterialTheme.typography.titleMedium)
       CategoryGrid(category, categories) { onEdit(value.copy(category = it)) }
       CategoryPicker(category, categories, onAddCategory, onAddSubcategory) { onEdit(value.copy(category = it)) }
      }
     }
     HorizontalDivider()
     Button(enabled = formValid, onClick = { onSave(false) }, modifier = Modifier
      .fillMaxWidth()
      .padding(top = 10.dp)) { Text(stringResource(R.string.editor_save_transaction)) }
     if (value.id == null) TextButton(enabled = formValid, onClick = { onSave(true) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.editor_save_and_add_another)) }
     Spacer(Modifier.height(8.dp))
    }
   }
  }
 }

}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "New expense")
@Composable
private fun EntryDialogPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  EntryDialog(
   categories = defaultCategories,
   onAddCategory = {},
   onAddSubcategory = {},
   value = Draft(null, "42.50", "Groceries", "Weekly shop", LocalDate.now().toString(), income = false, description = "Farmers market"),
   onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Edit income (dark)")
@Composable
private fun EntryDialogIncomeDarkPreview() {
 WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
  EntryDialog(
   categories = defaultCategories,
   onAddCategory = {},
   onAddSubcategory = {},
   value = Draft(7L, "2400.00", "", "", LocalDate.now().withDayOfMonth(1).toString(), income = true, description = "Paycheck"),
   onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}
