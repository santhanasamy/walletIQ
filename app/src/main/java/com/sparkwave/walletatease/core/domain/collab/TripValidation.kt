package com.sparkwave.walletatease.core.domain.collab

import java.time.LocalDate

/**
 * Validation functions for trip editing.
 * Extracted for testability.
 */

/**
 * Trip edit validation errors.
 */
internal enum class TripEditError {
    NAME_REQUIRED,
    INVALID_START_DATE,
    INVALID_END_DATE,
    END_BEFORE_START,
    INVALID_CURRENCY
}

/**
 * Validates trip edit parameters.
 * @return null if valid, error enum if invalid.
 */
internal fun validateTripEdit(
    name: String,
    emoji: String,
    startDate: String,
    endDate: String,
    currency: String
): TripEditError? {
    val trimmedName = name.trim()
    val trimmedEmoji = emoji.trim()
    val trimmedCurrency = currency.trim().uppercase()

    if (trimmedName.isEmpty()) {
        return TripEditError.NAME_REQUIRED
    }
    // Emoji can be empty (defaults to first letter of name) or any valid emoji/letter

    // Validate dates
    val start = try {
        LocalDate.parse(startDate)
    } catch (e: Exception) {
        return TripEditError.INVALID_START_DATE
    }
    val end = try {
        LocalDate.parse(endDate)
    } catch (e: Exception) {
        return TripEditError.INVALID_END_DATE
    }
    if (end.isBefore(start)) {
        return TripEditError.END_BEFORE_START
    }

    // Validate currency
    if (trimmedCurrency.length != 3 || !trimmedCurrency.all { it in 'A'..'Z' }) {
        return TripEditError.INVALID_CURRENCY
    }

    return null
}
