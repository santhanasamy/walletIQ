package com.sparkwave.walletatease.core.sync

/**
 * Current sync status exposed to the UI.
 */
internal data class SyncStatus(
    val enabled: Boolean,
    val state: State,
    val lastSyncAt: Long?,            // epoch ms, null if never synced
    val dirtyCount: Int,              // number of unsynced changes
    val error: String?,
    val quarantinedCount: Int = 0,    // changes the cloud rejected (sync_quarantine rows)
    // The Personal ledger's last successful sync (epoch ms), whatever ledger is active; null if never.
    // The account line and Ledger Details read this, so an active trip doesn't show the trip's time.
    val personalLastSyncAt: Long? = null
) {
    enum class State {
        IDLE,                          // sync is on, no pending work
        SYNCING,                       // push/pull in progress
        OFFLINE,                       // network unavailable
        ERROR,                         // last sync failed
        ATTENTION                      // sync works, but some changes were rejected (quarantined)
    }
}

/**
 * First-time sync merge choice when both device and cloud have data.
 * UI should present these options to the user.
 */
internal data class MergeChoice(
    val ledgerId: String,
    val deviceHasData: Boolean,
    val cloudHasData: Boolean
)

/**
 * User's decision on how to resolve first-time sync conflict.
 */
internal enum class MergeDecision {
    /** Replace device data with cloud data (after rescue backup) */
    USE_CLOUD,
    /** Merge both datasets (union by id, with category name collision handling) */
    MERGE_BOTH
}
