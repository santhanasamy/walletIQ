package com.sparkwave.walletatease.core.model.trip

/**
 * How an expense is split among participants.
 * Stored in the database, so values are persisted keys (never rename).
 */
internal enum class SplitMode {
    /** No split: personal expense in a trip ledger */
    NONE,

    /** Split equally among selected participants */
    EQUAL,

    /** Exact amount per participant (must sum to total) */
    EXACT,

    /** Percentage per participant (must sum to 100%) */
    PERCENT,

    /** Weight/shares per participant (e.g., 2:1:1) */
    SHARES
}
