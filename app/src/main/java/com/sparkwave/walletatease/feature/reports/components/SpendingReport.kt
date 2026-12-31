package com.sparkwave.walletatease.feature.reports.components

import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.EmptyState
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.feature.categories.components.ChartValue
import com.sparkwave.walletatease.feature.categories.components.DisplayChart
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.PanelCardPadding
import com.sparkwave.walletatease.core.designsystem.bleed
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.ui.expenseMoney
import com.sparkwave.walletatease.core.ui.components.BudgetGroupRow
import com.sparkwave.walletatease.core.model.BudgetGroup
import com.sparkwave.walletatease.core.model.BudgetChild
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.feature.home.components.SpendingDonut
import com.sparkwave.walletatease.feature.main.Report
import com.sparkwave.walletatease.feature.main.BudgetComparison
import java.time.YearMonth
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpendingReport(report: Report, onRange: (Int) -> Unit) {
    val (months, current, start, spending, series, income, expenses) = report
    val incomeLabel = stringResource(R.string.ledger_income)
    val expensesLabel = stringResource(R.string.ledger_expenses)
    PanelCard {
        SectionTitle(stringResource(R.string.insights_reports))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 3, 6, 12).forEach { count ->
                FilterChip(months == count, { onRange(count) }, {
                    Text(if (count == 1) stringResource(R.string.insights_this_month) else pluralStringResource(R.plurals.insights_months, count, count))
                })
            }
        }
        Text(stringResource(R.string.insights_date_range, start.toString(), current.toString()), style = MaterialTheme.typography.bodySmall)
    }
    PanelCard { SectionTitle(stringResource(R.string.insights_category_spending)); SpendingDonut(spending) }
    PanelCard {
        SectionTitle(stringResource(R.string.insights_monthly_spending))
        MonthlySeriesChart(series)
    }

    PanelCard {
        SectionTitle(stringResource(R.string.insights_income_vs_expenses))
        Text(stringResource(R.string.insights_income_amount, dollars(income)))
        Text(stringResource(R.string.insights_expenses_amount, dollars(expenses)))
        DisplayChart("cash_flow_report", listOf(incomeLabel to income, expensesLabel to expenses).filter { it.second > 0 }.map {
            ChartValue(it.first, it.second.toDouble(), dollars(it.second))
        })
    }
    PanelCard {
        SectionTitle(stringResource(R.string.insights_budget_vs_actual))
        Text(stringResource(R.string.insights_budget_comparison_note), style = MaterialTheme.typography.bodySmall)
        if (report.comparisons.isEmpty()) {
            EmptyState(
                glyph = AppGlyph.Budget,
                title = stringResource(R.string.insights_no_budgets),
                message = stringResource(R.string.insights_no_budgets_hint)
            )
        } else {
            // Convert BudgetComparison list to BudgetGroup (already parent-level from report())
            report.comparisons.forEachIndexed { index, (name, actual, limit) ->
                // Single thin divider between groups, full card width
                if (index > 0) HorizontalDivider(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding))

                // Create a BudgetGroup with no children for display (report comparisons are already parent-level)
                val group = BudgetGroup(
                    parent = name,
                    limit = limit.toLong(),
                    allocated = 0L,
                    unallocated = limit.toLong(),
                    spent = actual,
                    unbudgetedSpent = 0L,
                    children = emptyList(),
                    overCount = if (actual > limit.toLong()) 1 else 0,
                    hasChildren = false
                )
                BudgetGroupRow(group, threshold = 80)
            }
        }
    }
}

@Composable
private fun MonthlySeriesChart(series: List<Pair<String, Long>>) {
    var trend by rememberSaveable { mutableStateOf(false) }
    var selected by remember(series) { mutableIntStateOf(series.lastIndex) }
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!trend, { trend = false }, { Text(stringResource(R.string.insights_bars)) })
        FilterChip(trend, { trend = true }, { Text(stringResource(R.string.insights_trend)) })
    }
    val point = series[selected.coerceIn(series.indices)]
    val separator = stringResource(R.string.common_separator)
    Text(point.first + separator + dollars(point.second), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val colors = MaterialTheme.colorScheme
    val animated = remember(series, trend) { mutableStateOf(0f) }
    LaunchedEffect(series, trend) { animated.value = 1f }
    val progress by animateFloatAsState(if (LocalInspectionMode.current) 1f else animated.value, label = "Monthly spending chart")
    Canvas(Modifier.fillMaxWidth().height(125.dp).semantics {
        contentDescription = context.getString(R.string.insights_monthly_chart_desc)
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
        TextButton(enabled = selected > 0, onClick = { selected-- }) { Text(stringResource(R.string.insights_previous_month)) }
        TextButton(enabled = selected < series.lastIndex, onClick = { selected++ }) { Text(stringResource(R.string.insights_next_month)) }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Spending report (dark)")
@Composable
private fun SpendingReportPreview() {
    val current = YearMonth.now()
    val report = Report(
        months = 3, current = current, start = current.minusMonths(2),
        spending = mapOf("Groceries" to 38250L, "Eat Out" to 14600L, "Transport" to 9200L, "Entertainment" to 4500L),
        series = listOf("Oct" to 21800L, "Nov" to 19450L, "Dec" to 25300L),
        income = 720000L, expenses = 66550L,
        comparisons = listOf(
            BudgetComparison("Groceries", 38250L, 135000.toBigDecimal()),
            BudgetComparison("Eat Out", 14600L, 12000.toBigDecimal()),
            BudgetComparison("Transport", 9200L, 8000.toBigDecimal())
        )
    )
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SpendingReport(report, onRange = {})
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1400, name = "Spending report (light)")
@Composable
private fun SpendingReportLightPreview() {
    val current = YearMonth.now()
    val report = Report(
        months = 3, current = current, start = current.minusMonths(2),
        spending = mapOf("Groceries" to 38250L, "Eat Out" to 14600L, "Transport" to 9200L, "Entertainment" to 4500L),
        series = listOf("Oct" to 21800L, "Nov" to 19450L, "Dec" to 25300L),
        income = 720000L, expenses = 66550L,
        comparisons = listOf(
            BudgetComparison("Groceries", 38250L, 135000.toBigDecimal()),
            BudgetComparison("Eat Out", 14600L, 12000.toBigDecimal()),
            BudgetComparison("Transport", 9200L, 8000.toBigDecimal())
        )
    )
    WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SpendingReport(report, onRange = {})
        }
    }
}
