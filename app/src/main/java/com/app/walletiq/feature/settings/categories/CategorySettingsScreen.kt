package com.app.walletiq.feature.settings.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.feature.categories.components.CategorySelectors
import com.app.walletiq.feature.categories.components.CategoryPresentationSettings

@Composable
internal fun CategorySettingsScreen(
    categories: List<String>,
    onAddCategory: (Boolean) -> Unit,
    onEditCategory: (String) -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    PanelCard {
        SectionTitle(stringResource(R.string.ledger_categories))
        OutlinedButton(onClick = { onAddCategory(false) }) { Text(stringResource(R.string.ledger_add_category)) }
        OutlinedButton(enabled = categories.any { " › " !in it }, onClick = { onAddCategory(true) }) { Text(stringResource(R.string.ledger_add_subcategory)) }
        var selected by rememberSaveable { mutableStateOf("") }
        CategorySelectors(selected.takeIf { it in categories }.orEmpty(), categories) { selected = it }
        CategoryPresentationSettings(selected, categories)
        val validSelection = selected in categories
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = validSelection, onClick = { onEditCategory(selected) }) { Text(stringResource(R.string.common_edit)) }
            TextButton(enabled = validSelection, onClick = { onDeleteCategory(selected) }) { Text(stringResource(R.string.common_delete)) }
        }
    }
}
