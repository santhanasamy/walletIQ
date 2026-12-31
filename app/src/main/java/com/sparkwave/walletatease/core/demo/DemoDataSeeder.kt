package com.sparkwave.walletatease.core.demo

/**
 * Writes sample data for screenshots and manual testing.
 * Only debug builds bind an implementation (see `DebugDemoModule`); release builds get an empty Optional.
 */
internal interface DemoDataSeeder {
    /**
     * Adds demo transactions, budgets and recurring payments to the personal ledger and, when
     * [includeCollaboration] is true and sync is on, a shared ledger and a trip.
     * @return the number of entries written
     */
    suspend fun seed(includeCollaboration: Boolean): Result<Int>

    /**
     * True when demo data from an earlier load is still on the device, so loading again would
     * duplicate it. Deleted (tombstoned) rows don't count; rows synced in from another device do.
     */
    suspend fun isLoaded(): Boolean
}
