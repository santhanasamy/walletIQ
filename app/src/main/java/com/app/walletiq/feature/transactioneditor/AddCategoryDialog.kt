package com.app.walletiq.feature.transactioneditor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.app.walletiq.R
import com.app.walletiq.feature.categories.components.CategoryIconChoices
import com.app.walletiq.core.ui.asString
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.model.defaultCategories
import com.app.walletiq.feature.categories.CategoryDraft
import com.app.walletiq.feature.categories.CategoryTarget

@Composable internal fun AddCategoryDialog(
 categories: List<String>, value: CategoryDraft,
 onEdit: (CategoryDraft) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit
) {
 val (_, original, requireParent, icon, input, parent) = value
 var parentMenu by remember { mutableStateOf(false) }
 val problem = value.problem(categories)
 val topLevelLabel = stringResource(R.string.editor_top_level)
 AlertDialog(
  onDismissRequest = onDismiss,
  title = { Text(stringResource(if (original != null) R.string.editor_edit_category else if (requireParent) R.string.editor_add_subcategory else R.string.editor_add_category)) },
  text = {
   Column(Modifier.verticalScroll(rememberScrollState())) {
   OutlinedTextField(
    value = input,
    onValueChange = { onEdit(value.copy(input = it)) },
    label = { Text(stringResource(R.string.editor_category_name)) },
    singleLine = true,
    isError = problem != null,
    supportingText = problem?.let { { Text(it.asString()) } },
    modifier = Modifier.fillMaxWidth()
   )
   Box {
    TextButton(onClick = { parentMenu = true }) { Text(if (parent.isEmpty()) { if (requireParent) stringResource(R.string.editor_choose_parent) else topLevelLabel } else stringResource(R.string.editor_under_parent, parent)) }
    DropdownMenu(parentMenu, { parentMenu = false }) {
     ((if (requireParent) emptyList() else listOf("")) + categories.filter { " › " !in it && it != original }).forEach { option ->
      DropdownMenuItem(text = { Text(option.ifEmpty { topLevelLabel }) }, onClick = { onEdit(value.copy(parent = option)); parentMenu = false })
     }
    }
   }
       CategoryIconChoices(icon) { onEdit(value.copy(icon = it)) }
   }
  },
  confirmButton = {
   TextButton(enabled = value.valid(categories), onClick = onSave) { Text(stringResource(R.string.common_save)) }
  },
  dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
 )
}

@Preview(showBackground = true, widthDp = 390, name = "Add category dialog")
@Composable
private fun AddCategoryDialogPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  AddCategoryDialog(
   categories = defaultCategories,
   value = CategoryDraft(CategoryTarget.Settings, original = null, requireParent = false, icon = "", input = "Pets"),
   onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}
