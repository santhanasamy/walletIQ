package com.app.walletiq.feature.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme

@Composable
internal fun AddCategoryPills(onAddCategory: () -> Unit, onAddSubcategory: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AddPill(AppGlyph.Add, stringResource(R.string.editor_add_new_category), "add-new-category", onAddCategory, Modifier.weight(1f))
        AddPill(AppGlyph.Add, stringResource(R.string.editor_add_new_subcategory), "add-new-subcategory", onAddSubcategory, Modifier.weight(1f))
    }
}

@Composable
private fun AddPill(glyph: AppGlyph, label: String, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxHeight().testTag(tag),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) {
        AppIcon(glyph, Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Add category pills (light)")
@Composable
private fun AddCategoryPillsPreviewLight() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Surface { Column(Modifier.padding(16.dp)) { AddCategoryPills({}, {}) } }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Add category pills (dark)")
@Composable
private fun AddCategoryPillsPreviewDark() {
    WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
        Surface { Column(Modifier.padding(16.dp)) { AddCategoryPills({}, {}) } }
    }
}
