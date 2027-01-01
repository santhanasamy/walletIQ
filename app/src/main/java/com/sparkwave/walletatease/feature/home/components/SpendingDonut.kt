package com.sparkwave.walletatease.feature.home.components

import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.EmptyState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.feature.categories.components.CategoryMark
import com.sparkwave.walletatease.dollars
import kotlin.math.atan2
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextOverflow

private val accents = listOf(Color(0xFF10B981), Color(0xFF4E82E0), Color(0xFF8B5CF6), Color(0xFFDD9823), Color(0xFFEC6578), Color(0xFF25A6B5))

@Composable
internal fun SpendingDonut(spending: Map<String, Long>) {
    // Aggregate spending by parent
    val parentSpending = spending.entries.groupBy { (category, _) ->
        category.substringBefore(" › ")
    }.mapValues { (_, entries) -> entries.sumOf { it.value } }

    val data = parentSpending.filterValues { it > 0 }.toList().sortedByDescending { it.second }
    if (data.isEmpty()) {
        EmptyState(
            glyph = AppGlyph.Reports,
            title = stringResource(R.string.ledger_no_spending),
            message = stringResource(R.string.ledger_no_spending_hint)
        )
        return
    }
    val total = data.sumOf { it.second.toDouble() }
    val hues = accents
    var selected by remember(data) { mutableIntStateOf(-1) }
    val animation = remember(data) { mutableStateOf(0f) }
    LaunchedEffect(data) { animation.value = 1f }
    val reveal by animateFloatAsState(if (LocalInspectionMode.current) 1f else animation.value, label = "Spending distribution")
    val active = data.getOrNull(selected)
    val donutDesc = stringResource(R.string.ledger_spending_donut_desc)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(152.dp).padding(10.dp)
            .semantics { contentDescription = donutDesc }
            .pointerInput(data) {
                detectTapGestures { tap ->
                    val rotation = (Math.toDegrees(atan2((tap.y - size.height / 2f).toDouble(),
                        (tap.x - size.width / 2f).toDouble())) + 450.0) % 360.0
                    var end = 0.0
                    selected = data.indexOfFirst { (_, value) ->
                        end += 360.0 * value / total
                        rotation < end
                    }
                }
            }) {
            var start = -90f
            data.forEachIndexed { index, (_, value) ->
                val sweep = (360.0 * value / total).toFloat()
                drawArc(hues[index % hues.size].copy(alpha = if (selected < 0 || selected == index) 1f else 0.36f),
                    start, sweep * reveal, false, style = Stroke(if (selected == index) 18.dp.toPx() else 13.dp.toPx()))
                start += sweep
            }
        }
        Text(dollars(active?.second ?: total.toLong()), style = MaterialTheme.typography.labelLarge)
    }
    data.forEachIndexed { index, (name, amount) ->
        TextButton(onClick = { selected = if (selected == index) -1 else index }, modifier = Modifier.fillMaxWidth()) {
            CategoryMark(name, Modifier.size(25.dp))
            Spacer(Modifier.width(8.dp))
            Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.insights_amount_percent, dollars(amount), (amount * 100.0 / total).roundToInt()),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        }
    }
}
