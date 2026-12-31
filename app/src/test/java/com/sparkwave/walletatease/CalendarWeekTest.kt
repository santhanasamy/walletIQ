package com.sparkwave.walletatease

import com.sparkwave.walletatease.feature.calendar.components.weekIndexOf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarWeekTest {
    @Test
    fun weekIndexDecember2026() {
        val m = YearMonth.of(2026, 12)
        assertEquals(0, weekIndexOf(m, m.atDay(1)))
        assertEquals(0, weekIndexOf(m, m.atDay(6)))
        assertEquals(1, weekIndexOf(m, m.atDay(7)))
        assertEquals(1, weekIndexOf(m, m.atDay(8)))
        assertEquals(4, weekIndexOf(m, m.atDay(31)))
    }

    @Test
    fun monthStartingMondayHasNoOffset() {
        assertEquals(0, weekIndexOf(YearMonth.of(2026, 6), LocalDate.of(2026, 6, 7)))
    }
}
