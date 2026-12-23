package com.app.walletiq

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

internal typealias Entry = com.app.walletiq.core.model.Entry
internal typealias RecurringRule = com.app.walletiq.core.model.RecurringRule
internal typealias RecurringOccurrence = com.app.walletiq.core.model.RecurringOccurrence

internal data class CategoryForecast(
    val category: String,
    val recurringCents: BigDecimal,
    val monthlyOtherAverageCents: BigDecimal,
    val projectedOtherCents: BigDecimal
) {
    val projectedCents: BigDecimal get() = recurringCents + projectedOtherCents
}

internal data class MonthlyForecast(val categories: List<CategoryForecast>, val historyMonths: Int) {
    val totalCents: BigDecimal get() = categories.sumOf(CategoryForecast::projectedCents)
}

internal fun recurringDates(rule: RecurringRule, from: LocalDate, through: LocalDate): Sequence<LocalDate> {
    val start = LocalDate.parse(rule.start)
    val firstDate = maxOf(start, from, rule.effectiveOn?.let(LocalDate::parse) ?: start)
    val lastDate = minOf(through, rule.endDate?.let(LocalDate::parse) ?: through)
    if (firstDate > lastDate) return emptySequence()

    // Calculate from the original start date so short months do not shift later payments.
    val monthInterval = when (rule.frequency) {
        "Quarterly" -> 3L
        "Yearly" -> 12L
        else -> 1L
    }
    val dayInterval = when (rule.frequency) {
        "Daily" -> 1L
        "Weekly" -> 7L
        "Biweekly" -> 14L
        else -> 0L
    }
    val dayBased = dayInterval > 0L
    val firstIndex: Long
    val lastIndex: Long
    if (dayBased) {
        firstIndex = ChronoUnit.DAYS.between(start, firstDate) / dayInterval
        lastIndex = ChronoUnit.DAYS.between(start, lastDate) / dayInterval
    } else {
        val startMonth = YearMonth.from(start)
        firstIndex = ChronoUnit.MONTHS.between(startMonth, YearMonth.from(firstDate)) / monthInterval
        lastIndex = ChronoUnit.MONTHS.between(startMonth, YearMonth.from(lastDate)) / monthInterval
    }

    // Keep the same 5,000-occurrence limit used when posting recurring transactions.
    return (firstIndex..minOf(lastIndex, 4999L)).asSequence().map { index ->
        if (dayBased) start.plusDays(index * dayInterval) else start.plusMonths(index * monthInterval)
    }.filter { it in firstDate..lastDate }
}

internal fun monthlyForecast(
    month: YearMonth,
    currentMonth: YearMonth,
    categories: List<String>,
    entries: List<Entry>,
    rules: List<RecurringRule>,
    occurrences: List<RecurringOccurrence>
): MonthlyForecast {
    val incomeRuleIds = rules.filter(RecurringRule::income).mapTo(HashSet()) { it.id }
    val recurringIds = occurrences.asSequence()
        .filterNot { it.ruleId in incomeRuleIds }
        .mapTo(HashSet()) { it.entryId }
    val recurring = mutableMapOf<String, BigDecimal>()
    val recordedOther = mutableMapOf<String, BigDecimal>()
    val historicalOther = mutableMapOf<String, BigDecimal>()
    val historyStart = currentMonth.minusMonths(3)
    var firstExpenseMonth = currentMonth

    for (entry in entries) {
        if (entry.income) continue
        val entryMonth = YearMonth.from(LocalDate.parse(entry.date))
        val isRecurring = entry.id in recurringIds
        if (entryMonth < firstExpenseMonth) firstExpenseMonth = entryMonth
        if (entryMonth == month) {
            val recorded = if (isRecurring) recurring else recordedOther
            recorded.addCents(entry.category, entry.cents)
        }
        if (!isRecurring && entryMonth >= historyStart && entryMonth < currentMonth) {
            historicalOther.addCents(entry.category, entry.cents)
        }
    }

    val monthPrefix = "$month-"
    // A posted occurrence still suppresses regeneration when its transaction was deleted.
    val posted = occurrences.asSequence()
        .filter { it.date.startsWith(monthPrefix) }
        .groupBy({ it.ruleId }, { it.date })
        .mapValues { (_, dates) -> dates.toHashSet() }

    for (rule in rules) {
        if (!rule.active || rule.income) continue
        val postedDates = posted[rule.id].orEmpty()
        for (date in recurringDates(rule, month.atDay(1), month.atEndOfMonth())) {
            if (date.toString() !in postedDates) recurring.addCents(rule.category, rule.cents)
        }
    }

    val historyMonths = ChronoUnit.MONTHS.between(maxOf(firstExpenseMonth, historyStart), currentMonth).toInt()
    val forecastCategories = (categories + recurring.keys + recordedOther.keys + historicalOther.keys).distinct()
    val forecasts = forecastCategories.map { category ->
        val average = if (historyMonths == 0) BigDecimal.ZERO else historicalOther.centsFor(category)
            .divide(historyMonths.toBigDecimal(), 0, RoundingMode.HALF_UP)
        CategoryForecast(
            category = category,
            recurringCents = recurring.centsFor(category),
            monthlyOtherAverageCents = average,
            projectedOtherCents = maxOf(recordedOther.centsFor(category), average)
        )
    }
    return MonthlyForecast(forecasts, historyMonths)
}

private fun Map<String, BigDecimal>.centsFor(category: String): BigDecimal = get(category) ?: BigDecimal.ZERO

private fun MutableMap<String, BigDecimal>.addCents(category: String, cents: Long) {
    this[category] = centsFor(category) + cents.toBigDecimal()
}

internal fun nextRecurringDate(rule: RecurringRule, today: LocalDate = LocalDate.now()): LocalDate? {
    if (!rule.active) return null
    val begin = maxOf(today.plusDays(1), LocalDate.parse(rule.start))
    return recurringDates(rule, begin, begin.plusYears(1).plusDays(1)).firstOrNull()
}
