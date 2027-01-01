package com.sparkwave.walletatease.feature.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.model.financeIcons
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryIconChoices(selected: String, onSelect: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    OutlinedButton(onClick = { search = ""; show = true }) {
        CategoryMark(selected, Modifier.size(24.dp), override = selected)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.category_choose_icon))
    }
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        title = { Text(stringResource(R.string.category_icons_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(search, { search = it }, label = { Text(stringResource(R.string.category_search_icons)) }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    financeIcons.filter { it.contains(search.trim(), ignoreCase = true) }.forEach { name ->
                        item(key = name) {
                            TextButton(onClick = { onSelect(name); show = false }) {
                                CategoryMark(name, Modifier.size(28.dp), override = name)
                                Spacer(Modifier.width(8.dp))
                                Text(name)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { show = false }) { Text(stringResource(R.string.common_close)) } }
    )
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Category icon choices dark")
@Composable
private fun CategoryIconChoicesPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface {
            Box(Modifier.padding(16.dp)) {
                CategoryIconChoices(selected = "Groceries", onSelect = {})
            }
        }
    }
}
