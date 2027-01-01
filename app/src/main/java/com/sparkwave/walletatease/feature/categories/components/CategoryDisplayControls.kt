package com.sparkwave.walletatease.feature.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.feature.categories.categoryTitle
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.core.model.selectionForParent
import com.sparkwave.walletatease.core.model.selectorParents
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.categories.LocalSettings
import com.sparkwave.walletatease.core.ui.components.SelectField
import com.sparkwave.walletatease.core.ui.components.SelectionDialog
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun CategorySelectors(
    selected: String,
    categories: List<String>,
    singleLine: Boolean = false,
    onSelect: (String) -> Unit
) {
    val parent = selected.substringBefore(" › ")
    val children = categories.filter { parent.isNotEmpty() && it.startsWith("$parent › ") }
    var parentsOpen by rememberSaveable { mutableStateOf(false) }
    var childrenOpen by rememberSaveable { mutableStateOf(false) }

    val categoryField: @Composable (Modifier) -> Unit = { fieldModifier ->
        SelectField(
            label = stringResource(R.string.picker_label_category),
            value = if (parent.isEmpty()) stringResource(R.string.category_select) else categoryTitle(parent),
            onClick = { parentsOpen = true },
            modifier = fieldModifier,
            enabled = categories.isNotEmpty()
        )
    }
    val subcategoryField: @Composable (Modifier) -> Unit = { fieldModifier ->
        SelectField(
            label = stringResource(R.string.picker_label_subcategory),
            value = if (" › " in selected) selected.substringAfter(" › ") else stringResource(R.string.picker_value_none),
            onClick = { childrenOpen = true },
            modifier = fieldModifier,
            enabled = children.isNotEmpty()
        )
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (singleLine) {
            // Category and sub-category side by side, each taking half the width
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categoryField(Modifier.weight(1f))
                subcategoryField(Modifier.weight(1f))
            }
        } else {
            categoryField(Modifier)
            subcategoryField(Modifier)
        }

        if (parentsOpen) {
            SelectionDialog(
                title = stringResource(R.string.picker_title_category),
                options = selectorParents(categories),
                selected = parent.takeIf { it.isNotEmpty() },
                label = { categoryTitle(it) },
                onSelect = { onSelect(selectionForParent(it, categories)) },
                onDismiss = { parentsOpen = false },
                leading = { CategoryBadge(it, Modifier.size(28.dp)) }
            )
        }

        if (childrenOpen) {
            val subcategoryOptions = (if (parent in categories) listOf(parent) else emptyList()) + children
            SelectionDialog(
                title = stringResource(R.string.picker_title_subcategory),
                options = subcategoryOptions,
                selected = selected,
                label = { name ->
                    if (name == parent) stringResource(R.string.category_no_subcategory)
                    else categoryTitle(name).replace(name, name.substringAfter(" › "))
                },
                onSelect = { onSelect(it) },
                onDismiss = { childrenOpen = false },
                leading = { CategoryBadge(it, Modifier.size(28.dp)) }
            )
        }
    }
}

internal data class ChartValue(val label: String, val value: Double, val amount: String)


private enum class ChartMode { List, Bars, Ring }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisplayChart(key: String, values: List<ChartValue>, caption: String? = null, showPlainList: Boolean = false) {
    if (values.isEmpty()) return
    val vm = LocalSettings.current
    val saved = remember(vm, key) { vm?.mode(key) }?.collectAsStateWithLifecycle()?.value
    val mode = ChartMode.entries.firstOrNull { it.name == saved } ?: ChartMode.List
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChartMode.entries.forEach { option ->
            val label = when (option) {
                ChartMode.List -> stringResource(R.string.category_chart_list)
                ChartMode.Bars -> stringResource(R.string.category_chart_bars)
                ChartMode.Ring -> stringResource(R.string.category_chart_ring)
            }
            FilterChip(
                selected = option == mode,
                onClick = {
                    vm?.select(key, option.name)
                },
                label = { Text(label) }
            )
        }
    }

    if (mode == ChartMode.List && !showPlainList) return
    if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall)
    val palette = listOf(MaterialTheme.colorScheme.primary, Color(0xFF43A3B3), Color(0xFF9E78DD),
        Color(0xFFDA9362), Color(0xFF5E9B77), Color(0xFFC76C98))
    val max = values.maxOf { it.value }
    if (mode == ChartMode.Ring) {
        val total = values.sumOf { it.value }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(126.dp).padding(12.dp)) {
                var start = -90f
                values.forEachIndexed { index, item ->
                    val sweep = (360.0 * item.value / total).toFloat()
                    drawArc(palette[index % palette.size], start, sweep, false, style = Stroke(16.dp.toPx()))
                    start += sweep
                }
            }
        }
    }
    values.forEachIndexed { index, item ->
        val color = palette[index % palette.size]
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mode != ChartMode.List) Box(Modifier.size(9.dp).background(color, RoundedCornerShape(3.dp)))
            Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.amount, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
        }
        if (mode == ChartMode.Bars) {
            Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.fillMaxWidth((item.value / max).toFloat()).fillMaxHeight().background(color))
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Category selectors")
@Composable
private fun CategorySelectorsPreview() {
    val categories = defaultCategories + listOf("Groceries › Produce", "Groceries › Household")
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp)) {
            CategorySelectors(selected = "Groceries › Produce", categories = categories, onSelect = {})
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Display chart (dark)")
@Composable
private fun DisplayChartPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DisplayChart(
                key = "preview",
                values = listOf(
                    ChartValue("Groceries", 38250.0, dollars(38250)),
                    ChartValue("Eat Out", 14600.0, dollars(14600)),
                    ChartValue("Transport", 9200.0, dollars(9200))
                ),
                caption = "Last 3 months",
                showPlainList = true
            )
        }
    }
}
