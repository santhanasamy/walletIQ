package com.sparkwave.walletatease.feature.categories.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.feature.categories.LocalSettings
import com.sparkwave.walletatease.feature.categories.swatches

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryPresentationSettings(selected: String, categories: List<String>) {
    if (selected !in categories) return
    val vm = LocalSettings.current ?: return
    Text(stringResource(R.string.category_color))
    val colorNames = listOf(
        R.string.settings_color_green,
        R.string.settings_color_blue,
        R.string.settings_color_purple,
        R.string.settings_color_amber,
        R.string.settings_color_rose,
        R.string.settings_color_teal
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        swatches.forEachIndexed { index, shade ->
            val name = stringResource(colorNames[index])
            FilledTonalIconButton(onClick = {
                vm.update { copy(colors = colors + (selected to index)) }
            }, modifier = Modifier.semantics { contentDescription = name }) {
                Surface(Modifier.size(18.dp), color = shade, shape = CircleShape) {}
            }
        }
    }
    val group = selected.substringBefore(" › ")
    val siblings = if (" › " in selected) categories.filter { it.startsWith("$group › ") }
    else categories.filter { " › " !in it }
    val index = siblings.indexOf(selected)
    fun move(offset: Int) = vm.move(siblings, index, offset)
    Row {
        TextButton(enabled = index > 0, onClick = { move(-1) }) { Text(stringResource(R.string.category_move_up)) }
        TextButton(
            enabled = index in 0 until siblings.lastIndex,
            onClick = { move(1) }) { Text(stringResource(R.string.category_move_down)) }
    }
}
