package com.sparkwave.walletatease.feature.transactioneditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.feature.categories.components.CategoryIconChoices
import com.sparkwave.walletatease.feature.categories.components.CategoryBadge
import com.sparkwave.walletatease.core.ui.asString
import com.sparkwave.walletatease.core.ui.components.SelectField
import com.sparkwave.walletatease.core.ui.components.SelectionDialog
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.limitInput
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.feature.categories.CategoryDraft
import com.sparkwave.walletatease.feature.categories.CategoryTarget

@Composable internal fun AddCategoryDialog(
 categories: List<String>, value: CategoryDraft,
 onEdit: (CategoryDraft) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit
) {
 val (_, original, requireParent, icon, input, parent) = value
 var parentOpen by rememberSaveable { mutableStateOf(false) }
 val problem = value.problem(categories)
 val topLevelLabel = stringResource(R.string.editor_top_level)
 val categoryCap = integerResource(R.integer.limit_input_category)
 AlertDialog(
  onDismissRequest = onDismiss,
  title = { Text(stringResource(if (original != null) R.string.editor_edit_category else if (requireParent) R.string.editor_add_subcategory else R.string.editor_add_category)) },
  text = {
   Column(
    Modifier.verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(16.dp)
   ) {
    OutlinedTextField(
     value = input,
     onValueChange = { onEdit(value.copy(input = it.limitInput(categoryCap))) },
     label = { Text(stringResource(R.string.editor_category_name)) },
     singleLine = true,
     isError = problem != null,
     supportingText = problem?.let { { Text(it.asString()) } },
     modifier = Modifier.fillMaxWidth()
    )
    SelectField(
     label = stringResource(R.string.picker_label_parent),
     value = if (parent.isEmpty()) { if (requireParent) stringResource(R.string.editor_choose_parent) else topLevelLabel } else parent,
     onClick = { parentOpen = true },
     modifier = Modifier.fillMaxWidth()
    )
    Text(
     text = stringResource(R.string.category_choose_icon),
     style = MaterialTheme.typography.labelLarge
    )
    CategoryIconChoices(icon) { onEdit(value.copy(icon = it)) }
   }
  },
  confirmButton = {
   TextButton(enabled = value.valid(categories), onClick = onSave) { Text(stringResource(R.string.common_save)) }
  },
  dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
 )

 if (parentOpen) {
  SelectionDialog(
   title = stringResource(R.string.picker_title_parent),
   options = (if (requireParent) emptyList() else listOf("")) + categories.filter { " › " !in it && it != original },
   selected = parent,
   label = { it.ifEmpty { topLevelLabel } },
   onSelect = { onEdit(value.copy(parent = it)) },
   onDismiss = { parentOpen = false },
   leading = { if (it.isEmpty()) Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { AppIcon(AppGlyph.Category) } else CategoryBadge(it, Modifier.size(28.dp)) }
  )
 }
}

@Preview(showBackground = true, widthDp = 390, name = "Add category dialog")
@Composable
private fun AddCategoryDialogPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  AddCategoryDialog(
   categories = defaultCategories,
   value = CategoryDraft(CategoryTarget.Settings, original = null, requireParent = false, icon = "", input = "Pets"),
   onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}
