package com.sparkwave.walletatease.demo

import com.sparkwave.walletatease.core.model.categoryCatalog
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoDataTest {
    @Test
    fun personalEntriesStayInMonthUpToToday() {
        val today = LocalDate.of(2026, 12, 26)
        val d = demoPersonal(today)
        assertTrue(d.entries.size in 15..19)
        assertTrue(d.entries.all { it.date >= "2026-12-01" && it.date <= "2026-12-26" })
        assertEquals(1, d.entries.count { it.income })
    }

    @Test
    fun earlyInMonthClipsDates() =
        assertTrue(demoPersonal(LocalDate.of(2026, 12, 2)).entries.all { it.date <= "2026-12-02" })

    @Test
    fun usesBuiltInNamesAndExactBudgets() {
        val d = demoPersonal(LocalDate.of(2026, 12, 26))
        assertEquals(
            mapOf("Groceries" to 60000L, "Transport" to 25000L, "Entertainment" to 15000L, "Utilities › Electric" to 18000L),
            d.budgets
        )
        assertEquals(setOf("Subscriptions", "Salary"), d.rules.map { it.category }.toSet())
    }

    @Test
    fun tripEntriesWithinTripDates() =
        demoTripEntries(LocalDate.of(2026, 12, 26)).forEach { assertTrue(it.date in "2026-12-16".."2026-12-20") }

    @Test
    fun rulesStartOnFirstOfMonthAndAreMonthly() {
        val d = demoPersonal(LocalDate.of(2026, 12, 26))
        assertTrue(d.rules.all { it.start == "2026-12-01" && it.frequency == "Monthly" && it.active })
        assertEquals(1599L, d.rules.single { it.category == "Subscriptions" }.cents)
        assertEquals(520000L, d.rules.single { it.category == "Salary" && it.income }.cents)
        assertEquals("2026-12-01", d.entries.single { it.income }.date)
    }

    @Test
    fun everyCategoryIsBuiltIn() {
        val known = categoryCatalog.builtIn.toSet() + categoryCatalog.incomeTypes
        val today = LocalDate.of(2026, 12, 26)
        val used = demoPersonal(today).let { p -> p.entries.map { it.category } + p.budgets.keys + p.rules.map { it.category } } +
            demoSharedEntries(today).map { it.category } + demoTripEntries(today).map { it.category }
        assertEquals(emptyList<String>(), used.filterNot { it in known })
    }

    @Test
    fun sharedLedgerHasFourEntriesNotInFuture() {
        val today = LocalDate.of(2026, 12, 2)
        val shared = demoSharedEntries(today)
        assertEquals(4, shared.size)
        assertTrue(shared.all { it.date <= "2026-12-02" && it.cents > 0 })
        assertEquals(3, demoTripEntries(today).size)
        assertTrue(demoTripEntries(today).all { it.cents % 3 == 0L })
    }
}
