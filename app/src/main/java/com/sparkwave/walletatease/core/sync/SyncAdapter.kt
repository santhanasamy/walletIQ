package com.sparkwave.walletatease.core.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/**
 * Backend-neutral sync adapter contract.
 * Implementations (Firestore, Supabase, custom server) plug in here without touching the UI or Room.
 */
internal interface SyncAdapter {
    /** Adapter name for logging and diagnostics */
    val name: String

    /**
     * Push dirty records to the backend.
     * @return Result indicating success or failure with counts
     */
    suspend fun push(ledgerId: String, records: List<SyncRecord>): PushResult

    /**
     * Pull changes since the cursor for one collection.
     * @param since cursor from last pull, or null for initial sync
     * @return Page of records and new cursor
     */
    suspend fun pull(ledgerId: String, collection: String, since: SyncCursor?): PullPage

    /**
     * Realtime changes for the active ledger while the app is in foreground.
     * Returns a Flow of records as they arrive from the backend.
     */
    fun observe(ledgerId: String): Flow<List<SyncRecord>>

    /**
     * Fetch all ledgers accessible to the current user.
     * Used during first sync, ledger discovery and when checking membership.
     * Throws when the query fails: callers must never read a failure as "no ledgers".
     */
    suspend fun ledgersForCurrentUser(): List<RemoteLedger>
}

/**
 * Result of a push operation.
 */
internal sealed interface PushResult {
    data class Success(val recordsPushed: Int) : PushResult
    data class PartialSuccess(val recordsPushed: Int, val recordsFailed: Int, val error: String) : PushResult
    data class Failure(val error: String) : PushResult
}

/**
 * Page of changes from a pull operation.
 */
internal data class PullPage(
    val records: List<SyncRecord>,
    val newCursor: SyncCursor?
)

/**
 * Backend-agnostic sync record.
 * Maps to/from Room rows via SyncTable implementations.
 */
internal data class SyncRecord(
    val collection: String,          // "entries", "categories", "recurring", "budgets", "ledgers", "members", "settlements"
    val ledgerId: String,
    val id: String,
    val updatedAt: Long,             // client epoch ms
    val updatedBy: String,           // uid who made the change
    val deleted: Boolean,
    val payload: JsonObject          // collection-specific schema-versioned JSON
)

/**
 * Sync cursor for incremental pull.
 * Finding 6: Tracks both serverUpdatedAt and docId to handle batched writes with same timestamp.
 */
internal data class SyncCursor(
    val timestampMs: Long,           // serverUpdatedAt from last pull
    val ledgerId: String,
    val collection: String
)

/**
 * Remote ledger metadata from the backend.
 */
internal data class RemoteLedger(
    val id: String,
    val type: String,                 // PERSONAL, SHARED, TRIP
    val name: String,
    val emoji: String,
    val ownerUid: String,
    val memberUids: List<String>
)
