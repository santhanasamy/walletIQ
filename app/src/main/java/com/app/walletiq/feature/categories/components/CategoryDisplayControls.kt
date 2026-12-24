package com.app.walletiq.feature.categories.components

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.R
import com.app.walletiq.dollars
import com.app.walletiq.feature.categories.categoryTitle
import com.app.walletiq.core.model.defaultCategories
import com.app.walletiq.core.model.selectionForParent
import com.app.walletiq.core.model.selectorParents
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.categories.LocalSettings

@Composable
internal fun CategorySelectors(selected: String, categories: List<String>, onSelect: (String) -> Unit) {
    val parent = selected.substringBefore(" › ")
    val children = categories.filter { parent.isNotEmpty() && it.startsWith("$parent › ") }
    var parentsOpen by remember { mutableStateOf(false) }
    var childrenOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = categories.isNotEmpty(), onClick = { parentsOpen = true }) {
                Text(if (parent.isEmpty()) stringResource(R.string.category_select) else stringResource(
                    R.string.category_selector_title,
                    categoryTitle(parent)
                ), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(parentsOpen, { parentsOpen = false }) {
                selectorParents(categories).forEach { name ->
                    DropdownMenuItem(text = { Text(categoryTitle(name)) }, onClick = {
                        parentsOpen = false
                        onSelect(selectionForParent(name, categories))
                    })
                }
            }
        }
        Box(Modifier.fillMaxWidth()) {
            val hasChild = " › " in selected
            OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = children.isNotEmpty(), onClick = { childrenOpen = true }) {
                Text(if (hasChild) stringResource(R.string.category_subcategory_title, selected.substringAfter(" › ")) else stringResource(R.string.category_subcategory_none), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(childrenOpen, { childrenOpen = false }) {
                if (parent in categories) DropdownMenuItem(text = { Text(stringResource(R.string.category_no_subcategory)) }, onClick = {
                    onSelect(parent)
                    childrenOpen = false
                })
                children.forEach { name ->
                    val title = categoryTitle(name).replace(name, name.substringAfter(" › "))
                    DropdownMenuItem(text = { Text(title) }, onClick = {
                        onSelect(name)
                        childrenOpen = false
                    })
                }
            }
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
            Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text(item.amount, style = MaterialTheme.typography.bodySmall)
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
    WalletIQTheme(palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp)) {
            CategorySelectors(selected = "Groceries › Produce", categories = categories, onSelect = {})
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Display chart (dark)")
@Composable
private fun DisplayChartPreview() {
    WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DisplayChart(
                key = "preview",
                values = listOf(
                    ChartValue("Groceries", 38250.0, dollars(38250)),
                    ChartValue("Dining", 14600.0, dollars(14600)),
                    ChartValue("Transport", 9200.0, dollars(9200))
                ),
                caption = "Last 3 months",
                showPlainList = true
            )
        }
    }
}
