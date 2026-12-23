package com.app.walletiq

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
import androidx.compose.ui.unit.dp
import com.app.walletiq.categoryTitle
import java.math.BigDecimal
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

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

    LedgerPanel {
        SectionTitle("Monthly forecast")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !nextMonth, onClick = { nextMonth = false }, label = { Text("This month") })
            FilterChip(selected = nextMonth, onClick = { nextMonth = true }, label = { Text("Next month") })
        }
        Text("Estimated spending Â· $displayMonth", color = colors.onSurfaceVariant, style = typography.bodyMedium)
        Text(money(forecast.totalCents), color = colors.primary, style = typography.headlineMedium)
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Hide category estimates" else "Show category estimates")
        }

        if (expanded) {
            val months = forecast.historyMonths
            val explanation = if (months == 0) {
                "No completed months of expense history yet. The forecast uses recorded spending and scheduled payments."
            } else {
                val period = if (months == 1) "the last completed month" else "the last $months completed months"
                "The forecast adds recurring expenses to average other spending from $period. If recorded other spending is higher, the forecast uses that amount."
            }
            Text(explanation, color = colors.onSurfaceVariant, style = typography.bodySmall)

            val positive = forecast.categories.filter { it.projectedCents.signum() > 0 }
            if (positive.isEmpty()) Text("No category spending estimated for this month.", style = typography.bodySmall)
            if (positive.isNotEmpty()) DisplayChart("forecast", positive.map {
                ChartValue(categoryTitle(it.category), it.projectedCents.toDouble(), money(it.projectedCents))
            })
            positive.forEach { category ->
                HorizontalDivider(color = colors.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(categoryTitle(category.category), Modifier.weight(1f), style = typography.titleMedium)
                        Text(money(category.projectedCents), style = typography.titleMedium)
                    }
                    if (category.projectedCents.signum() != 0) {
                        val recurring = money(category.recurringCents)
                        val average = money(category.monthlyOtherAverageCents)
                        Text(
                            "Recurring $recurring Â· Avg. other $average",
                            color = colors.onSurfaceVariant,
                            style = typography.bodySmall
                        )
                    }
                    if (category.projectedOtherCents > category.monthlyOtherAverageCents) {
                        Text(
                            "Recorded other spending " + money(category.projectedOtherCents),
                            color = colors.onSurfaceVariant,
                            style = typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
