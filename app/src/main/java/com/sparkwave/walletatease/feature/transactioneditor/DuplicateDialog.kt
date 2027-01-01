package com.sparkwave.walletatease.feature.transactioneditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import java.time.LocalDate

@Composable
internal fun DuplicateDialog(value: Draft, back: () -> Unit, save: () -> Unit, discard: () -> Unit) {
 AlertDialog(
  onDismissRequest = back, title = { Text(stringResource(R.string.editor_duplicate_title)) },
  text = {
   Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.editor_duplicate_message, dollars(requireNotNull(value.cents)), value.date))
    Text(stringResource(if (value.id == null) R.string.editor_duplicate_discard_note else R.string.editor_duplicate_delete_note))
    TextButton(enabled = !value.saving, onClick = discard) {
     Text(stringResource(if (value.id == null) R.string.editor_delete_draft else R.string.editor_delete_transaction), color = MaterialTheme.colorScheme.error)
    }
   }
  },
  confirmButton = { Button(enabled = !value.saving, onClick = save) { Text(stringResource(R.string.editor_save_anyway)) } },
  dismissButton = { TextButton(enabled = !value.saving, onClick = back) { Text(stringResource(R.string.editor_back_to_edit)) } }
 )
}

@Preview(showBackground = true, widthDp = 390, name = "Duplicate warning")
@Composable
private fun DuplicateDialogPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  DuplicateDialog(
   value = Draft(null, "38.75", "Eat Out", "", LocalDate.now().toString(), income = false, description = "Dinner", duplicate = true),
   back = {}, save = {}, discard = {}
  )
 }
}
