package com.sparkwave.walletatease.feature.reports

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.feature.main.Report
import com.sparkwave.walletatease.feature.reports.components.SpendingReport
import com.sparkwave.walletatease.feature.reports.components.MonthlyForecastPanel
import java.time.YearMonth

@Composable
internal fun ReportsScreen(
    insets: PaddingValues,
    report: Report,
    current: YearMonth,
    forecasts: List<MonthlyForecast>,
    onRange: (Int) -> Unit,
    isTrip: Boolean = false,
    tripMembers: List<com.sparkwave.walletatease.core.model.Member> = emptyList(),
    spentByPerson: Map<String, Long> = emptyMap(),
    paidByPerson: Map<String, Long> = emptyMap()
) {
    ScreenContent(insets) {
        if (isTrip && tripMembers.isNotEmpty()) {
            com.sparkwave.walletatease.feature.reports.components.TripPersonReport(
                members = tripMembers,
                spentByPerson = spentByPerson,
                paidByPerson = paidByPerson
            )
        }
        SpendingReport(report, onRange)
        if (!isTrip) {
            MonthlyForecastPanel(current, forecasts)
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun ReportsScreenPreview() {
    val month = YearMonth.of(2026, 12)
    val report = Report(
        months = 3,
        current = month,
        start = month.minusMonths(2),
        spending = mapOf("Groceries" to 45000L, "Eat Out" to 20000L),
        series = listOf("Oct" to 55000L, "Nov" to 48000L, "Dec" to 52000L),
        income = 720000L,
        expenses = 155000L,
        comparisons = emptyList()
    )
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        ReportsScreen(
            insets = PaddingValues(),
            report = report,
            current = month,
            forecasts = emptyList(),
            onRange = {}
        )
    }
}
