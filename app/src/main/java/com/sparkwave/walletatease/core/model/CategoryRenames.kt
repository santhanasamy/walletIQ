package com.sparkwave.walletatease.core.model

import java.util.Locale

/**
 * Shared category rename mapping used by both migration (ExpenseDatabase v10→v11)
 * and backup restore (format 9).
 *
 * Maps old category names to new names for the v11 rename:
 * - "Dining" → "Eat Out" (and all children)
 * - "Utilities › Gas" → "Utilities › Home Gas"
 * - "Home Maintenance" → "Housing › Home Maintenance" (top-level moved to Housing child)
 */
internal fun migratedCategoryName(name: String): String {
    // Exact matches first
    val exactRenames = mapOf(
        "Dining" to "Eat Out",
        "Utilities › Gas" to "Utilities › Home Gas",
        "Home Maintenance" to "Housing › Home Maintenance"
    )
    exactRenames[name]?.let { return it }

    // Check if it's a Dining child
    if (name.startsWith("Dining › ")) {
        return "Eat Out › ${name.removePrefix("Dining › ")}"
    }

    return name
}

/**
 * Returns all old→new pairs from the migration mapping.
 * Used by the migration to enumerate all renames.
 */
internal val categoryRenamePairs: Map<String, String> by lazy {
    mapOf(
        "Dining" to "Eat Out",
        "Dining › Breakfast" to "Eat Out › Breakfast",
        "Dining › Lunch" to "Eat Out › Lunch",
        "Dining › Dinner" to "Eat Out › Dinner",
        "Dining › Snack" to "Eat Out › Snack",
        "Dining › Tea/Coffee" to "Eat Out › Tea/Coffee",
        "Dining › Dessert" to "Eat Out › Dessert",
        "Dining › Fast Food" to "Eat Out › Fast Food",
        "Dining › Takeout" to "Eat Out › Takeout",
        "Dining › Other" to "Eat Out › Other",
        "Utilities › Gas" to "Utilities › Home Gas",
        "Home Maintenance" to "Housing › Home Maintenance"
    )
}
