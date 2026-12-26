package com.app.walletiq.core.sync

import android.content.ContentValues
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.app.walletiq.core.data.database.ExpenseDatabase
import com.app.walletiq.core.sync.tables.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates sync between Room and the backend through a pluggable SyncAdapter.
 * Implements the push/pull cycle with last-writer-wins conflict resolution.
 */
@Singleton
internal class SyncEngine @Inject constructor(
    internal val database: ExpenseDatabase,  // Finding 11: Expose database for SyncDataSafetyGate
    private val adapter: SyncAdapter
) {
    private val tables: List<SyncTable> = listOf(
        LedgersTable,
        MembersTable,
        CategoriesTable,
        EntriesTable,
        RecurringTable,
        BudgetsTable,
        SettlementsTable
    )

    /**
     * Sync one ledger: push dirty rows, then pull changes for each collection.
     * @return Result with counts or error
     */
    suspend fun syncLedger(ledgerId: String): SyncResult {
        val db = database.openHelper.writableDatabase

        return try {
            // 1. Push dirty rows
            val dirtyRecords = mutableListOf<Pair<SyncRecord, Long>>()
            for (table in tables) {
                dirtyRecords.addAll(table.dirty(db, ledgerId))
            }

            var pushedCount = 0
            if (dirtyRecords.isNotEmpty()) {
                val records = dirtyRecords.map { it.first }
                when (val result = adapter.push(ledgerId, records)) {
                    is PushResult.Success -> {
                        pushedCount = result.recordsPushed
                        // Mark clean only if local_rev hasn't changed
                        for ((record, rev) in dirtyRecords) {
                            val table = tables.first { it.collection == record.collection }
                            // Finding 4: Pass ledgerId to markClean for proper scoping
                            table.markClean(db, record.ledgerId, record.id, rev)
                        }
                    }
                    is PushResult.PartialSuccess -> {
                        // Finding 7: Don't mark all clean on partial failure
                        // For v1, we don't have per-record success info, so mark none clean
                        // They'll retry on next sync
                        pushedCount = result.recordsPushed
                        // TODO: When adapter returns per-record success info, mark only successful ones clean
                    }
                    is PushResult.Failure -> {
                        return SyncResult.Error(result.error)
                    }
                }
            }

            // 2. Pull changes for each collection
            var pulledCount = 0

            for (table in tables) {
                val cursor = loadCursor(db, ledgerId, table.collection)
                val page = adapter.pull(ledgerId, table.collection, cursor)

                // The adapter returns every change since the cursor (it pages internally).
                for (record in page.records) {
                    table.apply(db, record)
                    pulledCount++
                }

                // Update cursor
                page.newCursor?.let { saveCursor(db, it) }
            }

            // Update last success timestamp
            updateLastSuccess(db, ledgerId)

            SyncResult.Success(pushedCount, pulledCount)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: com.app.walletiq.core.sync.firestore.PermissionDeniedException) {
            return handleSyncError(db, ledgerId, e)
        } catch (e: com.app.walletiq.core.sync.firestore.SessionExpiredException) {
            SyncResult.SessionExpired
        } catch (e: com.app.walletiq.core.sync.firestore.NetworkUnavailableException) {
            SyncResult.NetworkUnavailable
        } catch (e: Exception) {
            SyncResult.Error(e.message ?: "Unknown sync error")
        }
    }

    /**
     * Finding 8: Handle permission denied by verifying membership loss before removal.
     * Finding 13: Use typed exceptions instead of string matching.
     */
    private suspend fun handleSyncError(
        db: SupportSQLiteDatabase,
        ledgerId: String,
        e: com.app.walletiq.core.sync.firestore.PermissionDeniedException
    ): SyncResult {
        // Check if this is a shared/trip ledger
        val ledgerInfo = db.query(
            "SELECT type, dirty FROM ledgers WHERE id = ?",
            arrayOf(ledgerId)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0) to (cursor.getInt(1) == 1)
            } else {
                null
            }
        }

        if (ledgerInfo == null) {
            return SyncResult.Error("Ledger not found: $ledgerId")
        }

        val (ledgerType, isDirty) = ledgerInfo

        // Personal ledger - don't delete, just report error
        if (ledgerType == "PERSONAL") {
            return SyncResult.Error("Permission denied for personal ledger")
        }

        // Unpushed local changes would be lost with the ledger: keep it until they are safe.
        if (isDirty || dirtyCount(ledgerId) > 0) {
            return SyncResult.Error("Cannot access ledger with unsynced changes: ${e.message}")
        }

        // Finding 8: Verify membership was actually lost before removing
        // Don't remove if the ledger has never been pushed successfully (isDirty && no last_success_at)
        val hasBeenSynced = db.query(
            "SELECT last_success_at FROM sync_state WHERE ledger_id = ? AND collection = 'ledgers'",
            arrayOf(ledgerId)
        ).use { cursor ->
            cursor.moveToFirst() && cursor.getLong(0) > 0
        }

        if (!hasBeenSynced) {
            // Never synced, so permission denied means we can't create it, not that we were removed
            return SyncResult.Error("Cannot access ledger: ${e.message}")
        }

        // Verify with the membership query. Only a successful answer that leaves this ledger out
        // proves the user was removed; a failed query proves nothing, so keep the local copy.
        val remoteLedgers = try {
            adapter.ledgersForCurrentUser()
        } catch (verifyException: kotlin.coroutines.cancellation.CancellationException) {
            throw verifyException
        } catch (verifyException: Exception) {
            return SyncResult.Error("Cannot verify ledger membership: ${verifyException.message}")
        }
        if (remoteLedgers.any { it.id == ledgerId }) {
            // We still have access - the error was transient or for a different reason
            return SyncResult.Error("Temporary permission error: ${e.message}")
        }

        // Confirmed: we lost access. Finding 8: Hard-delete all rows including splits and settlements
        try {
            database.runInTransaction {
                db.execSQL("DELETE FROM entry_splits WHERE entry_id IN (SELECT id FROM entries WHERE ledger_id = ?)", arrayOf(ledgerId))
                db.execSQL("DELETE FROM entries WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM categories WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM recurring WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM budgets WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM settlements WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM ledger_members WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM ledgers WHERE id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM sync_state WHERE ledger_id = ?", arrayOf(ledgerId))
            }
            return SyncResult.RemovedFromLedger(ledgerId)
        } catch (deleteException: Exception) {
            return SyncResult.Error("Failed to remove ledger: ${deleteException.message}")
        }
    }

    /**
     * Count dirty rows for a ledger across all tables.
     */
    fun dirtyCount(ledgerId: String): Int {
        val db = database.openHelper.readableDatabase
        var count = 0
        for (table in tables) {
            db.query("""
                SELECT COUNT(*) FROM ${tableNameForCollection(table.collection)}
                WHERE ${if (table.collection == "ledgers") "id" else "ledger_id"} = ? AND dirty = 1
            """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
                if (cursor.moveToFirst()) {
                    count += cursor.getInt(0)
                }
            }
        }
        return count
    }

    /**
     * Finds the shared and trip ledgers the user belongs to remotely that this device doesn't have yet
     * (an invite accepted here or on another device, a ledger created elsewhere), and hands each one to
     * [seed] so it exists locally before the per-ledger pull runs. Personal ledgers are never discovered:
     * enabling sync adopts or claims the personal ledger.
     *
     * Throws when the membership query fails, so a failure is never mistaken for "no ledgers".
     * @return the ids that were seeded
     */
    suspend fun discoverRemoteLedgers(seed: (RemoteLedger) -> Unit): List<String> {
        val remote = adapter.ledgersForCurrentUser()
        val db = database.openHelper.readableDatabase
        val seeded = mutableListOf<String>()
        for (ledger in remote) {
            if (ledger.type == "PERSONAL" || ledger.id.isBlank()) continue
            val known = db.query("SELECT 1 FROM ledgers WHERE id = ?", arrayOf(ledger.id)).use { it.moveToFirst() }
            if (known) continue
            seed(ledger)
            seeded += ledger.id
        }
        return seeded
    }

    /**
     * Get remote ledgers accessible to the current user.
     * Used for first-time sync conflict detection.
     */
    suspend fun getRemoteLedgers(): List<RemoteLedger> {
        return adapter.ledgersForCurrentUser()
    }

    /**
     * Pull changes for a single collection.
     * Used for first-time sync conflict detection.
     */
    suspend fun pullCollection(ledgerId: String, collection: String, since: SyncCursor?): PullPage {
        return adapter.pull(ledgerId, collection, since)
    }

    /**
     * Observe realtime changes for the active ledger.
     */
    fun observeChanges(ledgerId: String): Flow<Int> = flow {
        adapter.observe(ledgerId).collect { records ->
            if (records.isNotEmpty()) {
                val db = database.openHelper.writableDatabase
                for (record in records) {
                    val table = tables.first { it.collection == record.collection }
                    table.apply(db, record)
                }
                emit(records.size)
            }
        }
    }

    /**
     * Pull cursor = newest serverUpdatedAt already applied for (ledger, collection).
     * Pulls restart 30s earlier to tolerate out-of-order server commits; records seen
     * twice are re-applied, which is a no-op under last-writer-wins.
     */
    private fun loadCursor(db: SupportSQLiteDatabase, ledgerId: String, collection: String): SyncCursor? {
        db.query(
            "SELECT cursor_ms FROM sync_state WHERE ledger_id = ? AND collection = ?",
            arrayOf(ledgerId, collection)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val timestampMs = cursor.getLong(0)
                if (timestampMs > 0) return SyncCursor(timestampMs - CURSOR_OVERLAP_MS, ledgerId, collection)
            }
        }
        return null
    }

    /** Advances the stored cursor without touching last_success_at or last_error. */
    private fun saveCursor(db: SupportSQLiteDatabase, cursor: SyncCursor) {
        db.execSQL(
            "INSERT OR IGNORE INTO sync_state (ledger_id, collection, cursor_ms) VALUES (?, ?, 0)",
            arrayOf(cursor.ledgerId, cursor.collection)
        )
        db.execSQL(
            "UPDATE sync_state SET cursor_ms = MAX(cursor_ms, ?) WHERE ledger_id = ? AND collection = ?",
            arrayOf(cursor.timestampMs, cursor.ledgerId, cursor.collection)
        )
    }

    private fun updateLastSuccess(db: SupportSQLiteDatabase, ledgerId: String) {
        val now = Instant.now().toEpochMilli()
        for (table in tables) {
            db.execSQL("""
                INSERT OR REPLACE INTO sync_state (ledger_id, collection, cursor_ms, last_success_at, last_error)
                VALUES (?, ?, COALESCE((SELECT cursor_ms FROM sync_state WHERE ledger_id = ? AND collection = ?), 0), ?, NULL)
            """.trimIndent(), arrayOf(ledgerId, table.collection, ledgerId, table.collection, now))
        }
    }

    private fun tableNameForCollection(collection: String): String = when (collection) {
        "ledgers" -> "ledgers"
        "members" -> "ledger_members"
        "categories" -> "categories"
        "entries" -> "entries"
        "recurring" -> "recurring"
        "budgets" -> "budgets"
        "settlements" -> "settlements"
        else -> throw IllegalArgumentException("Unknown collection: $collection")
    }
}

/**
 * Result of a sync operation.
 * Finding 13: Typed results instead of error string matching.
 */
internal sealed interface SyncResult {
    data class Success(val pushed: Int, val pulled: Int) : SyncResult
    data class Error(val message: String) : SyncResult
    data class RemovedFromLedger(val ledgerId: String) : SyncResult
    data object SessionExpired : SyncResult
    data object NetworkUnavailable : SyncResult
}

private const val CURSOR_OVERLAP_MS = 30_000L
