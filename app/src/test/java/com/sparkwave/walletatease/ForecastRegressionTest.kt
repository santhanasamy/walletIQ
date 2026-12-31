package com.sparkwave.walletatease

import com.sparkwave.walletatease.feature.categories.categoryBudgetSpending
import com.sparkwave.walletatease.feature.reports.monthlyForecast
import com.sparkwave.walletatease.feature.reports.nextRecurringDate
import com.sparkwave.walletatease.feature.reports.recurringDates
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class ForecastRegressionTest {
    private val rule = RecurringRule("5", 1200, "Rent", "", "2024-01-31", "Monthly", true, null, false)
    private val month = YearMonth.of(2024, 4)
    private fun dates(r: RecurringRule, end: String) =
        recurringDates(r, LocalDate.parse(r.start), LocalDate.parse(end)).map { it.toString() }.toList()

    @Test fun monthEndRecoversAfterLeapFebruary() {
        assertEquals(listOf("2024-01-31", "2024-02-29", "2024-03-31"), dates(rule, "2024-03-31"))
    }

    @Test fun quarterlyAndYearlyUseOriginalAnchor() {
        assertEquals("2024-07-31", dates(rule.copy(frequency = "Quarterly"), "2024-08-01").last())
        val leap = rule.copy(start = "2024-02-29", frequency = "Yearly")
        assertEquals("2025-02-28", dates(leap, "2025-03-01").last())
        assertEquals("2028-02-29", dates(leap, "2028-03-01").last())
    }

    @Test fun dailyWeeklyAndBiweeklyIncludeEndDate() {
        for ((frequency, count) in mapOf("Daily" to 29, "Weekly" to 5, "Biweekly" to 3)) {
            val result = dates(rule.copy(frequency = frequency, endDate = "2024-02-28"), "2024-03-31")
            assertEquals(count, result.size)
            assertEquals("2024-02-28", result.last())
        }
    }

    @Test fun editedScheduleDoesNotBackfillAndPausedHasNoNextDate() {
        assertEquals(listOf("2024-03-31"), dates(rule.copy(effectiveOn = "2024-03-05"), "2024-03-31"))
        assertNull(nextRecurringDate(rule.copy(active = false), month.atDay(1)))
        assertNull(nextRecurringDate(rule.copy(endDate = "2024-03-31"), month.atDay(1)))
    }

    @Test fun deletedPostedOccurrenceIsNotForecastAgain() {
        val posted = RecurringOccurrence("5", "2024-04-30", "99")
        val result = monthlyForecast(month, month, listOf("Rent"), emptyList(), listOf(rule), listOf(posted))
        assertEquals(0L, result.totalCents.longValueExact())
    }

    @Test fun forecastUsesActualPostedAmountAndExcludesIncomeAndPausedRules() {
        val entries = listOf(Entry("1", 999, "Rent", "", "2024-04-30", false),
            Entry("2", 8000, "Income", "", "2024-04-01", true))
        val rules = listOf(rule, rule.copy(id = "6", income = true), rule.copy(id = "7", active = false))
        val result = monthlyForecast(month, month, emptyList(), entries, rules,
            listOf(RecurringOccurrence("5", "2024-04-30", "1")))
        assertEquals(999L, result.totalCents.longValueExact())
    }

    @Test fun historicalAverageIncludesZeroMonthsAndExcludesScheduledPayments() {
        val entries = listOf(Entry("1", 1001, "Food", "", "2024-01-03", false),
            Entry("2", 1200, "Rent", "", "2024-02-29", false),
            Entry("3", 400, "Food", "", "2024-04-01", false))
        val result = monthlyForecast(month, month, emptyList(), entries, listOf(rule),
            listOf(RecurringOccurrence("5", "2024-02-29", "2")))
        assertEquals(3, result.historyMonths)
        assertEquals(334L, result.categories.single { it.category == "Food" }.monthlyOtherAverageCents.longValueExact())
        assertEquals(1600L, result.totalCents.longValueExact())
    }

    @Test fun parentBudgetIncludesChildrenOnlyOnce() {
        val spending = mapOf("Utilities" to 40L, "Utilities › Home Gas" to 50L, "Gas" to 70L)
        assertEquals(90L, categoryBudgetSpending("Utilities", spending))
        assertEquals(50L, categoryBudgetSpending("Utilities › Home Gas", spending))
    }
}
