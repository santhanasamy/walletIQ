package com.app.walletiq.feature.transactioneditor

import android.content.res.Configuration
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.feature.categories.components.CategoryGrid
import com.app.walletiq.feature.categories.components.filterCategories
import com.app.walletiq.feature.categories.components.CategoryMark
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.ui.activeCurrency
import com.app.walletiq.core.ui.components.BottomAction
import com.app.walletiq.core.ui.components.BottomActionBar
import com.app.walletiq.core.model.categoryCatalog
import com.app.walletiq.core.model.defaultCategories
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
 var searchQuery by rememberSaveable { mutableStateOf("") }

 Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
  Scaffold(
   topBar = {
    TopAppBar(
     title = {
      Text(
       stringResource(if (value.id == null) R.string.editor_new_transaction else R.string.editor_edit_transaction),
       style = MaterialTheme.typography.titleMedium
      )
     },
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
     primary = BottomAction(
      label = stringResource(R.string.common_save),
      onClick = { onSave(false) },
      enabled = formValid,
      tag = "save-button"
     ),
     secondary = if (value.id == null) BottomAction(
      label = stringResource(R.string.editor_add_another),
      onClick = { onSave(true) },
      enabled = formValid,
      tag = "add-another-button"
     ) else null,
     cancel = BottomAction(
      label = stringResource(R.string.common_cancel),
      onClick = onDismiss,
      tag = "cancel-button"
     )
    )
   }
  ) { padding ->
   Column(Modifier.fillMaxSize().padding(padding)) {
   // Expense | Income tabs, edge to edge
   PrimaryTabRow(selectedTabIndex = if (income) 1 else 0) {
     Tab(
      selected = !income,
      onClick = { onEdit(value.copy(income = false, category = value.expenseCategory)) },
      text = { Text(stringResource(R.string.editor_expense)) }
     )
     Tab(
      selected = income,
      onClick = {
       onEdit(value.copy(
        income = true,
        category = value.incomeType.ifBlank { categoryCatalog.incomeTypes.firstOrNull().orEmpty() }
       ))
      },
      text = { Text(stringResource(R.string.editor_income)) }
     )
    }
   Column(
    Modifier
     .fillMaxSize()
     .verticalScroll(rememberScrollState())
     .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
   ) {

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
    val quickNotes = if (income) emptyList() else categoryCatalog.notes(category)
    if (quickNotes.isNotEmpty()) {
     Text(stringResource(R.string.editor_quick_notes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
     FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      quickNotes.forEach { quickNote ->
       FilterChip(
        selected = note == quickNote,
        onClick = { onEdit(value.copy(note = if (note == quickNote) "" else quickNote)) },
        label = { Text(quickNote) },
        modifier = Modifier.testTag("note-pill-$quickNote")
       )
      }
     }
    }
    if (income) {
     Text(stringResource(R.string.editor_income_type), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("income-type-section-title"))
     IncomeTypeGrid(category, categoryCatalog.incomeTypes, modifier = Modifier.testTag("income-type-grid")) { onEdit(value.copy(category = it, incomeType = it)) }
    } else {
     Text(stringResource(R.string.editor_category), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("category-section-title"))
     val filteredCategories = filterCategories(categories, searchQuery)
     CategoryPicker(
      category,
      filteredCategories,
      onAddCategory,
      onAddSubcategory,
      { onEdit(value.copy(category = it, expenseCategory = it)) },
      searchQuery,
      { searchQuery = it }
     )
     CategoryGrid(category, filteredCategories, modifier = Modifier.testTag("category-grid")) {
      onEdit(value.copy(category = it, expenseCategory = it))
     }
    }
   }
   }
  }
 }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncomeTypeGrid(selected: String, incomeTypes: List<String>, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        incomeTypes.forEach { incomeType ->
            FilterChip(
                selected = selected == incomeType,
                onClick = { onSelect(incomeType) },
                label = { Text(incomeType) },
                leadingIcon = {
                    CategoryMark(incomeType, Modifier.size(26.dp))
                }
            )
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
   value = Draft(7L, "2400.00", "Salary", "", LocalDate.now().withDayOfMonth(1).toString(), income = true, description = "Paycheck", incomeType = "Salary"),
   onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}
