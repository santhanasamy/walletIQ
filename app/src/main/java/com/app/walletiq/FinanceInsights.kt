package com.app.walletiq

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.roundToInt

private val accents = listOf(Color(0xFF10B981), Color(0xFF4E82E0), Color(0xFF8B5CF6), Color(0xFFDD9823), Color(0xFFEC6578), Color(0xFF25A6B5))

@Composable
internal fun DashboardGreeting() {
    val name = displaySettings?.name.orEmpty().trim()
    val greeting = when (LocalTime.now().hour) {
        in 0..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    Text(if (name.isBlank()) greeting else "$greeting, $name", style = MaterialTheme.typography.headlineMedium)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DashboardActions(expense: () -> Unit, income: () -> Unit, reports: () -> Unit, budgets: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onClick = expense) { LedgerIcon(TrackerGlyph.Outflow, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add expense") }
        FilledTonalButton(onClick = income) { LedgerIcon(TrackerGlyph.Inflow, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add income") }
        OutlinedButton(onClick = reports) { Text("View reports") }
        OutlinedButton(onClick = budgets) { Text("Manage budgets") }
    }
}

@Composable
internal fun SpendingDonut(spending: Map<String, Long>) {
    val data = spending.filterValues { it > 0 }.toList().sortedByDescending { it.second }
    if (data.isEmpty()) { Text("No spending for this period."); return }
    val total = data.sumOf { it.second.toDouble() }
    val hues = accents
    var selected by remember(data) { mutableIntStateOf(-1) }
    val animation = remember(data) { mutableStateOf(0f) }
    LaunchedEffect(data) { animation.value = 1f }
    val reveal by animateFloatAsState(if (LocalInspectionMode.current) 1f else animation.value, label = "Spending distribution")
    val active = data.getOrNull(selected)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(152.dp).padding(10.dp)
            .semantics { contentDescription = "Spending donut. Select a category below to hear its value." }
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
            Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
            Text(dollars(amount) + " Â· " + (amount * 100.0 / total).roundToInt() + "%",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FinanceReports(report: com.app.walletiq.feature.home.Report, onRange: (Int) -> Unit) {
    val (months, current, start, spending, series, income, expenses) = report
    LedgerPanel {
        SectionTitle("Reports")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 3, 6, 12).forEach { count ->
                FilterChip(months == count, { onRange(count) }, { Text(if (count == 1) "This month" else "$count months") })
            }
        }
        Text(start.toString() + " to " + current.toString(), style = MaterialTheme.typography.bodySmall)
    }
    LedgerPanel { SectionTitle("Category spending"); SpendingDonut(spending) }
    LedgerPanel {
        SectionTitle("Monthly spending")
        MonthlySeriesChart(series)
    }

    LedgerPanel {
        SectionTitle("Income versus expenses")
        Text("Income Â· " + dollars(income))
        Text("Expenses Â· " + dollars(expenses))
        DisplayChart("cash_flow_report", listOf("Income" to income, "Expenses" to expenses).filter { it.second > 0 }.map {
            ChartValue(it.first, it.second.toDouble(), dollars(it.second))
        })
    }
    LedgerPanel {
        SectionTitle("Budget versus actual")
        Text("Monthly limits are compared with spending across the selected months.", style = MaterialTheme.typography.bodySmall)
        if (report.comparisons.isEmpty()) Text("No category budgets set.")
        report.comparisons.forEach { (name, actual, limit) ->
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(expenseMoney(actual.toBigDecimal()) + " spent / " + expenseMoney(limit) + " budgeted")
            val ceiling = maxOf(actual.toDouble(), limit.toDouble(), 1.0)
            val actualProgress by animateFloatAsState((actual / ceiling).toFloat(), label = "Actual spending")
            val budgetProgress by animateFloatAsState((limit.toDouble() / ceiling).toFloat(), label = "Budget amount")
            LinearProgressIndicator(
                progress = { actualProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                color = if (actual.toBigDecimal() > limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            LinearProgressIndicator(
                progress = { budgetProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun MonthlySeriesChart(series: List<Pair<String, Long>>) {
    var trend by rememberSaveable { mutableStateOf(false) }
    var selected by remember(series) { mutableIntStateOf(series.lastIndex) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!trend, { trend = false }, { Text("Bars") })
        FilterChip(trend, { trend = true }, { Text("Trend") })
    }
    val point = series[selected.coerceIn(series.indices)]
    Text(point.first + " Â· " + dollars(point.second), style = MaterialTheme.typography.titleMedium)
    val colors = MaterialTheme.colorScheme
    val animated = remember(series, trend) { mutableStateOf(0f) }
    LaunchedEffect(series, trend) { animated.value = 1f }
    val progress by animateFloatAsState(if (LocalInspectionMode.current) 1f else animated.value, label = "Monthly spending chart")
    Canvas(Modifier.fillMaxWidth().height(125.dp).semantics {
        contentDescription = "Monthly chart. Use Previous month and Next month to reveal values."
    }.pointerInput(series) {
        detectTapGestures { selected = ((it.x / size.width) * series.size).toInt().coerceIn(series.indices) }
    }) {
        val step = size.width / series.size
        val high = series.maxOf { it.second }.coerceAtLeast(1)
        val dots = series.mapIndexed { index, (_, value) ->
            Offset(step * (index + 0.5f), size.height - (size.height - 10.dp.toPx()) * (value.toDouble() / high).toFloat() * progress - 4.dp.toPx())
        }
        if (trend) dots.zipWithNext().forEach { (from, to) -> drawLine(colors.primary, from, to, 3.dp.toPx()) }
        dots.forEachIndexed { index, dot ->
            val color = if (index == selected) colors.primary else colors.secondary.copy(alpha = 0.55f)
            if (trend) drawCircle(color, 4.dp.toPx(), dot)
            else drawLine(color, dot, Offset(dot.x, size.height), step * 0.55f)
        }
    }
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        TextButton(enabled = selected > 0, onClick = { selected-- }) { Text("Previous month") }
        TextButton(enabled = selected < series.lastIndex, onClick = { selected++ }) { Text("Next month") }
    }
}
