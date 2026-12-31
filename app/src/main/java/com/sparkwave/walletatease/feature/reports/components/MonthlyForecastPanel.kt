package com.sparkwave.walletatease.feature.reports.components

import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.ui.components.EmptyState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.feature.categories.categoryTitle
import com.sparkwave.walletatease.feature.categories.components.ChartValue
import com.sparkwave.walletatease.feature.categories.components.DisplayChart
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.feature.reports.CategoryForecast
import com.sparkwave.walletatease.feature.reports.MonthlyForecast
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.ui.expenseMoney
import java.math.BigDecimal
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonthlyForecastPanel(currentMonth: YearMonth, forecasts: List<MonthlyForecast>) {
    var nextMonth by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val month = if (nextMonth) currentMonth.plusMonths(1) else currentMonth
    val forecast = forecasts[if (nextMonth) 1 else 0]
    fun money(cents: BigDecimal) = expenseMoney(cents)
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val displayMonth = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))

    PanelCard {
        SectionTitle(stringResource(R.string.forecast_monthly_forecast))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !nextMonth, onClick = { nextMonth = false }, label = { Text(stringResource(R.string.forecast_this_month)) })
            FilterChip(selected = nextMonth, onClick = { nextMonth = true }, label = { Text(stringResource(R.string.forecast_next_month)) })
        }
        Text(stringResource(R.string.forecast_estimated_spending, displayMonth), color = colors.onSurfaceVariant, style = typography.bodyMedium)
        Text(money(forecast.totalCents), color = colors.primary, style = typography.headlineMedium)
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.forecast_hide_estimates else R.string.forecast_show_estimates))
        }

        if (expanded) {
            val months = forecast.historyMonths
            val explanation = if (months == 0) {
                stringResource(R.string.forecast_no_history)
            } else if (months == 1) {
                stringResource(R.string.forecast_history_one_month)
            } else {
                stringResource(R.string.forecast_history_multiple_months, months)
            }
            Text(explanation, color = colors.onSurfaceVariant, style = typography.bodySmall)

            val positive = forecast.categories.filter { it.projectedCents.signum() > 0 }
            if (positive.isEmpty()) EmptyState(glyph = AppGlyph.Reports, title = stringResource(R.string.forecast_no_spending))
            if (positive.isNotEmpty()) DisplayChart("forecast", positive.map {
                ChartValue(categoryTitle(it.category), it.projectedCents.toDouble(), money(it.projectedCents))
            })
            positive.forEach { category ->
                HorizontalDivider(color = colors.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(categoryTitle(category.category), Modifier.weight(1f), style = typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(money(category.projectedCents), style = typography.titleMedium, maxLines = 1, softWrap = false)
                    }
                    if (category.projectedCents.signum() != 0) {
                        val recurring = money(category.recurringCents)
                        val average = money(category.monthlyOtherAverageCents)
                        Text(
                            stringResource(R.string.forecast_breakdown, recurring, average),
                            color = colors.onSurfaceVariant,
                            style = typography.bodySmall
                        )
                    }
                    if (category.projectedOtherCents > category.monthlyOtherAverageCents) {
                        Text(
                            stringResource(R.string.forecast_recorded_other, money(category.projectedOtherCents)),
                            color = colors.onSurfaceVariant,
                            style = typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Monthly forecast")
@Composable
private fun MonthlyForecastPanelPreview() {
    fun category(name: String, recurring: Long, average: Long, other: Long) =
        CategoryForecast(name, BigDecimal.valueOf(recurring), BigDecimal.valueOf(average), BigDecimal.valueOf(other))
    val forecasts = listOf(
        MonthlyForecast(listOf(
            category("Housing", 145000, 0, 0),
            category("Groceries", 0, 41200, 43800),
            category("Eat Out", 0, 13500, 9800)
        ), historyMonths = 3),
        MonthlyForecast(listOf(
            category("Housing", 145000, 0, 0),
            category("Groceries", 0, 41200, 41200),
            category("Utilities", 8900, 0, 0)
        ), historyMonths = 3)
    )
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        MonthlyForecastPanel(YearMonth.now(), forecasts)
    }
}
