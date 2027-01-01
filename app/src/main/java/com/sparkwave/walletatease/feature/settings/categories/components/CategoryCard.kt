package com.sparkwave.walletatease.feature.settings.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PackIcon
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.resolveIconKey
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.categories.components.markIconKey
import com.sparkwave.walletatease.feature.categories.swatches

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryCard(
    name: String,
    subcategories: List<String>,
    categoryIcons: Map<String, String>,
    isIncome: Boolean,
    isCustom: Boolean,
    onEdit: (String) -> Unit,
    onIconTap: (String) -> Unit,
    onAddSubcategory: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme

    PanelCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconTile(
                name = name,
                categoryIcons = categoryIcons,
                onClick = { onIconTap(name) }
            )

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (isCustom) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = colors.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.category_manage_custom_tag),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            if (isCustom) {
                IconButton(onClick = { onEdit(name) }) {
                    AppIcon(AppGlyph.Edit, description = stringResource(R.string.common_edit))
                }
            }
        }

        if (!isIncome) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                subcategories.forEach { subcat ->
                    SubcategoryPill(
                        name = subcat,
                        categoryIcons = categoryIcons,
                        onEdit = onEdit
                    )
                }

                AddSubcategoryPill(onClick = { onAddSubcategory(name) })
            }
        }
    }
}

@Composable
private fun CategoryIconTile(
    name: String,
    categoryIcons: Map<String, String>,
    onClick: () -> Unit
) {
    val assigned = categoryIcons[name]
    val iconKey = markIconKey(assigned, null, name)

    val colorIndex = name.hashCode().let { if (it < 0) -it else it }
    val color = swatches[colorIndex % swatches.size]

    Surface(
        modifier = Modifier
            .size(44.dp)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = color.copy(alpha = 0.16f)
    ) {
        Box(
            Modifier
                .padding(8.dp)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (iconKey != null) {
                PackIcon(key = iconKey, tint = color)
            }
        }
    }
}

@Composable
private fun SubcategoryPill(
    name: String,
    categoryIcons: Map<String, String>,
    onEdit: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val displayName = name.substringAfter(" › ")
    val assigned = categoryIcons[name]
    val iconKey = markIconKey(assigned, null, name)
    val isBuiltIn = categoryCatalog.builtIn.contains(name)

    val colorIndex = name.hashCode().let { if (it < 0) -it else it }
    val color = swatches[colorIndex % swatches.size]

    Surface(
        onClick = { onEdit(name) },
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.12f))
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = if (isBuiltIn) 8.dp else 4.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconKey != null) {
                Box(
                    Modifier
                        .size(20.dp)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PackIcon(key = iconKey, tint = color, modifier = Modifier.size(16.dp))
                }
            }

            Text(
                text = displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!isBuiltIn) {
                IconButton(
                    onClick = { onEdit(name) },
                    modifier = Modifier.size(28.dp)
                ) {
                    AppIcon(
                        AppGlyph.Edit,
                        modifier = Modifier
                            .size(16.dp)
                            .alpha(0.6f),
                        description = stringResource(R.string.common_edit)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSubcategoryPill(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.3f))
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(
                AppGlyph.Add,
                modifier = Modifier.size(16.dp),
                description = null
            )

            Text(
                text = stringResource(R.string.category_manage_add_subcategory),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Category card (light)")
@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Category card (dark)"
)
@Composable
private fun CategoryCardPreview() {
    WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CategoryCard(
                name = "Groceries",
                subcategories = listOf("Groceries › Produce", "Groceries › Household"),
                categoryIcons = emptyMap(),
                isIncome = false,
                isCustom = false,
                onEdit = {},
                onIconTap = {},
                onAddSubcategory = {}
            )

            CategoryCard(
                name = "CustomCategory",
                subcategories = emptyList(),
                categoryIcons = emptyMap(),
                isIncome = false,
                isCustom = true,
                onEdit = {},
                onIconTap = {},
                onAddSubcategory = {}
            )
        }
    }
}
