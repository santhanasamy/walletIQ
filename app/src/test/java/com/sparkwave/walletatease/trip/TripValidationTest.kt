package com.sparkwave.walletatease.trip

import com.sparkwave.walletatease.core.domain.collab.TripEditError
import com.sparkwave.walletatease.core.domain.collab.validateTripEdit
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for trip edit validation logic.
 */
class TripValidationTest {

    @Test
    fun `validateTripEdit - valid inputs`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "USD"
        )
        assertNull(error)
    }

    @Test
    fun `validateTripEdit - trims whitespace`() {
        val error = validateTripEdit(
            name = "  Summer Trip  ",
            emoji = "  ☀️  ",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "  usd  "
        )
        assertNull("Trimmed inputs should be valid", error)
    }

    @Test
    fun `validateTripEdit - blank name`() {
        val error = validateTripEdit(
            name = "   ",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "USD"
        )
        assertEquals(TripEditError.NAME_REQUIRED, error)
    }

    @Test
    fun `validateTripEdit - blank emoji is valid (defaults to first letter)`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "   ",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "USD"
        )
        assertNull("Blank emoji should be valid (UI defaults to first letter)", error)
    }

    @Test
    fun `validateTripEdit - invalid start date format`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "06/01/2026",
            endDate = "2026-06-10",
            currency = "USD"
        )
        assertEquals(TripEditError.INVALID_START_DATE, error)
    }

    @Test
    fun `validateTripEdit - invalid end date format`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "not-a-date",
            currency = "USD"
        )
        assertEquals(TripEditError.INVALID_END_DATE, error)
    }

    @Test
    fun `validateTripEdit - end date before start date`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "2026-06-10",
            endDate = "2026-06-01",
            currency = "USD"
        )
        assertEquals(TripEditError.END_BEFORE_START, error)
    }

    @Test
    fun `validateTripEdit - same start and end date is valid`() {
        val error = validateTripEdit(
            name = "One Day Trip",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "2026-06-01",
            currency = "USD"
        )
        assertNull("Same date should be valid", error)
    }

    @Test
    fun `validateTripEdit - currency too short`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "US"
        )
        assertEquals(TripEditError.INVALID_CURRENCY, error)
    }

    @Test
    fun `validateTripEdit - currency too long`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "USDD"
        )
        assertEquals(TripEditError.INVALID_CURRENCY, error)
    }

    @Test
    fun `validateTripEdit - currency with numbers`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "US1"
        )
        assertEquals(TripEditError.INVALID_CURRENCY, error)
    }

    @Test
    fun `validateTripEdit - lowercase currency gets uppercased and validated`() {
        val error = validateTripEdit(
            name = "Summer Trip",
            emoji = "☀️",
            startDate = "2026-06-01",
            endDate = "2026-06-10",
            currency = "usd"
        )
        assertNull("Lowercase currency should be valid after uppercasing", error)
    }
}
