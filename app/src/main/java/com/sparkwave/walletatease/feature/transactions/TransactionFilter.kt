package com.sparkwave.walletatease.feature.transactions

import com.sparkwave.walletatease.Entry
import com.sparkwave.walletatease.core.data.backup.ExportScope
import java.time.LocalDate
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** The date-range chips on the Transactions tab. */
internal enum class TxRange { THIS_MONTH, PREVIOUS_MONTH, ALL_TIME, CUSTOM }

/** The Transactions range filter. [from] and [to] only matter for [TxRange.CUSTOM] and are inclusive. */
internal data class TxFilter(val range: TxRange = TxRange.THIS_MONTH, val from: LocalDate? = null, val to: LocalDate? = null)

/** The inclusive dates this filter keeps, or null for all time (a custom range without both ends is all time). */
internal fun TxFilter.bounds(today: LocalDate): ClosedRange<LocalDate>? = when (range) {
    TxRange.THIS_MONTH -> YearMonth.from(today).let { it.atDay(1)..it.atEndOfMonth() }
    TxRange.PREVIOUS_MONTH -> YearMonth.from(today).minusMonths(1).let { it.atDay(1)..it.atEndOfMonth() }
    TxRange.ALL_TIME -> null
    TxRange.CUSTOM -> if (from != null && to != null && !to.isBefore(from)) from..to else null
}

/** The file-name scope of a CSV export that matches this filter. */
internal fun TxFilter.exportScope(today: LocalDate): ExportScope =
    bounds(today)?.let { ExportScope.Range(it.start, it.endInclusive) } ?: ExportScope.All

/** Keeps the entries whose ISO date falls inside the filter's bounds. */
internal fun filterTransactions(entries: List<Entry>, filter: TxFilter, today: LocalDate): List<Entry> {
    val bounds = filter.bounds(today) ?: return entries
    val start = bounds.start.toString()
    val end = bounds.endInclusive.toString()
    return entries.filter { it.date >= start && it.date <= end }
}

/** What the export confirm dialog shows: how many rows and their income and expense totals in cents. */
internal data class ExportSummary(val count: Int, val income: Long, val expenses: Long)

internal fun exportSummary(entries: List<Entry>): ExportSummary = ExportSummary(
    count = entries.size,
    income = entries.filter(Entry::income).sumOf(Entry::cents),
    expenses = entries.filterNot(Entry::income).sumOf(Entry::cents)
)

/** "06/15/2026 – 12/31/2026" in the locale's short date order, always with a 4-digit year and 2-digit day and month. */
internal fun rangeLabel(from: LocalDate, to: LocalDate, locale: Locale): String {
    val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale)
        .replace(Regex("y+"), "yyyy")
        .replace(Regex("M+"), "MM")
        .replace(Regex("d+"), "dd")
    val formatter = DateTimeFormatter.ofPattern(pattern, locale)
    return "${from.format(formatter)} – ${to.format(formatter)}"
}
