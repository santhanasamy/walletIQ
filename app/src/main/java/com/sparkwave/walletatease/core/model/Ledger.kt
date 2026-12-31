package com.sparkwave.walletatease.core.model

internal data class Entry(
    val id: String,
    val cents: Long,
    val category: String,
    val note: String,
    val date: String,
    val income: Boolean,
    val description: String = ""
)

internal data class RecurringRule(
    val id: String,
    val cents: Long,
    val category: String,
    val note: String,
    val start: String,
    val frequency: String,
    val active: Boolean,
    val endDate: String?,
    val income: Boolean,
    val effectiveOn: String? = null
)

internal data class RecurringOccurrence(val ruleId: String, val date: String, val entryId: String)

/**
 * Renamed from Ledger to LedgerData to distinguish from LedgerInfo (ledger metadata).
 * This is the full aggregate containing entries, budgets, rules for a single ledger.
 */
internal data class LedgerData(
    val entries: List<Entry>,
    val budgets: Map<String, Long>,
    val rules: List<RecurringRule>,
    val occurrences: List<RecurringOccurrence>,
    val categories: List<String>,
    val icons: Map<String, String>,
    val iconOverrides: Set<String> = emptySet(),
    // Whole-trip spending limit; only trip ledgers set it.
    val tripBudget: Long? = null
)

/** Budget "category" the Set budget dialog uses for a trip's overall limit. Not a real category. */
internal const val TRIP_TOTAL_BUDGET = "__TRIP_TOTAL__"

/** Stored `budgets.category_id` of a trip's overall limit; no category row has this id. */
internal const val TRIP_TOTAL_BUDGET_ID = "trip:total"
