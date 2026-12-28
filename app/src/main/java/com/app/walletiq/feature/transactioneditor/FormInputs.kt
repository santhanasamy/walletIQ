package com.app.walletiq.feature.transactioneditor

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.feature.categories.components.CategoryActionChips
import com.app.walletiq.feature.categories.components.CategorySelectors
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.ui.activeCurrency
import com.app.walletiq.core.ui.amountPrefix
import java.time.LocalDate

@Composable
internal fun frequencyLabel(key: String): String = when (key) {
 "Daily" -> stringResource(R.string.plan_frequency_daily)
 "Weekly" -> stringResource(R.string.plan_frequency_weekly)
 "Biweekly" -> stringResource(R.string.plan_frequency_biweekly)
 "Monthly" -> stringResource(R.string.plan_frequency_monthly)
 "Quarterly" -> stringResource(R.string.plan_frequency_quarterly)
 "Yearly" -> stringResource(R.string.plan_frequency_yearly)
 else -> key
}

@Composable
internal fun DateInput(value: String, onChange: (String) -> Unit, label: String) {
 val context = androidx.compose.ui.platform.LocalContext.current
 val initial = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
 // Calendar button sits inside the field so the date spans the full width like the other fields
 OutlinedTextField(
  value, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
  trailingIcon = {
   IconButton(onClick = {
    DatePickerDialog(
     context,
     { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day).toString()) },
     initial.year, initial.monthValue - 1, initial.dayOfMonth
    ).show()
   }) {
    AppIcon(AppGlyph.Calendar, description = stringResource(R.string.editor_pick_label, label))
   }
  }
 )
}

@Composable
internal fun CategoryPicker(
 selected: String,
 categories: List<String>,
 onAddCategory: () -> Unit,
 onAddSubcategory: () -> Unit,
 onChange: (String) -> Unit,
 searchQuery: String,
 onSearchQueryChange: (String) -> Unit
) {
 var searchExpanded by rememberSaveable { mutableStateOf(false) }

 Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
  CategoryActionChips(
   onReorder = null,
   onAddCategory = onAddCategory,
   onAddSubcategory = onAddSubcategory,
   searchQuery = searchQuery,
   onSearchQueryChange = onSearchQueryChange,
   searchExpanded = searchExpanded,
   onSearchExpandedChange = { searchExpanded = it }
  )
  CategorySelectors(selected, categories, onSelect = onChange)
 }
}

@Composable
internal fun AmountInput(value: String, onChange: (String) -> Unit, label: String = stringResource(R.string.editor_amount_label, activeCurrency().currencyCode)) {
 OutlinedTextField(
  value,
  onChange,
  label = { Text(label) },
  prefix = amountPrefix(value)?.let { p -> { Text(p) } },
  modifier = Modifier.fillMaxWidth(),
  singleLine = true,
  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
 )
}
