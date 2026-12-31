package com.sparkwave.walletatease.demo

import com.sparkwave.walletatease.core.model.Entry
import com.sparkwave.walletatease.core.model.RecurringRule
import java.time.LocalDate

/** Demo content for the personal ledger. Category names are built-ins from `catelog_categories_default.json`. */
internal data class DemoPersonal(val entries: List<Entry>, val budgets: Map<String, Long>, val rules: List<RecurringRule>)

internal const val DEMO_SHARED_NAME = "Household"
internal const val DEMO_SHARED_EMOJI = "🏠"
internal const val DEMO_TRIP_NAME = "Orlando"
internal const val DEMO_TRIP_EMOJI = "✈️"

/** Trip participants as email to display name. */
internal val demoTripParticipants = listOf("sam@example.com" to "Sam", "alex@example.com" to "Alex")

/** First and last day of the demo trip: today-10 .. today-6. */
internal fun demoTripDates(today: LocalDate): Pair<LocalDate, LocalDate> = today.minusDays(10) to today.minusDays(6)

private data class Row(val day: Int, val cents: Long, val category: String, val note: String, val income: Boolean = false)

private val personalRows = listOf(
    Row(1, 520000, "Salary", "Monthly salary", income = true),
    Row(1, 4235, "Groceries", "Publix"),
    Row(2, 1850, "Transport", "Bus pass top-up"),
    Row(3, 1275, "Eat Out › Lunch", "Lunch with team"),
    Row(5, 9640, "Utilities › Electric", "Electric bill"),
    Row(6, 6520, "Utilities › Internet", "Home internet"),
    Row(8, 11890, "Groceries", "Costco"),
    Row(9, 2400, "Entertainment", "Movie night"),
    Row(11, 4500, "Transport", "Fuel"),
    Row(12, 525, "Eat Out › Tea/Coffee", "Coffee"),
    Row(14, 3999, "Shopping", "New headphones"),
    Row(15, 4500, "Utilities › Mobile", "Phone plan"),
    Row(17, 2500, "Health", "Pharmacy"),
    Row(19, 7315, "Groceries", "Walmart"),
    Row(21, 3500, "Entertainment", "Concert tickets"),
    Row(23, 2800, "Personal Care", "Haircut"),
    Row(25, 3000, "Fitness", "Gym day pass")
)

private val sharedRows = listOf(
    Row(2, 15480, "Groceries", "Weekly shop"),
    Row(7, 8200, "Utilities › Water", "Water bill"),
    Row(13, 12500, "Housing › Home Maintenance", "Plumber"),
    Row(20, 6450, "Eat Out › Dinner", "Family dinner")
)

/** Builds dated entries in the month of [today], clipped so no date is after [today]. */
private fun List<Row>.inMonth(today: LocalDate): List<Entry> = map { row ->
    val day = row.day.coerceIn(1, today.lengthOfMonth())
    val date = minOf(today.withDayOfMonth(day), today)
    Entry("", row.cents, row.category, row.note, date.toString(), row.income)
}

internal fun demoPersonal(today: LocalDate): DemoPersonal {
    val first = today.withDayOfMonth(1).toString()
    return DemoPersonal(
        entries = personalRows.inMonth(today),
        budgets = linkedMapOf(
            "Groceries" to 60000L,
            "Transport" to 25000L,
            "Entertainment" to 15000L,
            "Utilities › Electric" to 18000L
        ),
        rules = listOf(
            RecurringRule("", 1599, "Subscriptions", "Streaming", first, "Monthly", true, null, income = false),
            RecurringRule("", 520000, "Salary", "Monthly salary", first, "Monthly", true, null, income = true)
        )
    )
}

internal fun demoSharedEntries(today: LocalDate): List<Entry> = sharedRows.inMonth(today)

/** Trip expenses; amounts divide by 3 so an EQUAL split over the three members has no remainder. */
internal fun demoTripEntries(today: LocalDate): List<Entry> {
    val (start, end) = demoTripDates(today)
    return listOf(
        Entry("", 32100, "Travel", "Flights", start.toString(), false),
        Entry("", 8640, "Eat Out › Dinner", "Dinner at Disney Springs", start.plusDays(2).toString(), false),
        Entry("", 45000, "Entertainment", "Theme park tickets", end.toString(), false)
    )
}
