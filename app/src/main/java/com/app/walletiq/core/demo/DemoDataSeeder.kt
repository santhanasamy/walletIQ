package com.app.walletiq.core.demo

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
}
