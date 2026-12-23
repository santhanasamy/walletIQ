package com.app.walletiq

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.walletiq.categoryTitle

@Composable
internal fun CategorySelectors(selected: String, categories: List<String>, onSelect: (String) -> Unit) {
    val parent = selected.substringBefore(" â€º ")
    val children = categories.filter { parent.isNotEmpty() && it.startsWith("$parent â€º ") }
    var parentsOpen by remember { mutableStateOf(false) }
    var childrenOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = categories.isNotEmpty(), onClick = { parentsOpen = true }) {
                Text(if (parent.isEmpty()) "Select category" else "Category Â· " + categoryTitle(
                    parent
                ), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(parentsOpen, { parentsOpen = false }) {
                categories.filter { " â€º " !in it }.forEach { name ->
                    DropdownMenuItem(text = { Text(categoryTitle(name)) }, onClick = {
                        parentsOpen = false
                        onSelect(name)
                    })
                }
            }
        }
        Box(Modifier.fillMaxWidth()) {
            val hasChild = " â€º " in selected
            OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = children.isNotEmpty(), onClick = { childrenOpen = true }) {
                Text(if (hasChild) "Subcategory Â· " + selected.substringAfter(" â€º ") else "Subcategory Â· None", maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(childrenOpen, { childrenOpen = false }) {
                if (parent in categories) DropdownMenuItem(text = { Text("No subcategory") }, onClick = {
                    onSelect(parent)
                    childrenOpen = false
                })
                children.forEach { name ->
                    val title = categoryTitle(name).replace(name, name.substringAfter(" â€º "))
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


private enum class ChartMode(val label: String) { List("List"), Bars("Bars"), Ring("Ring") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisplayChart(key: String, values: List<ChartValue>, caption: String? = null, showPlainList: Boolean = false) {
    if (values.isEmpty()) return
    val vm = LocalSettings.current
    val saved = remember(vm, key) { vm?.mode(key) }?.collectAsStateWithLifecycle()?.value
    val mode = ChartMode.entries.firstOrNull { it.name == saved } ?: ChartMode.List
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChartMode.entries.forEach { option ->
            FilterChip(
                selected = option == mode,
                onClick = {
                    vm?.select(key, option.name)
                },
                label = { Text(option.label) }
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
