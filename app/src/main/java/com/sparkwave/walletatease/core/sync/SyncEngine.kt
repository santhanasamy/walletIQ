package com.sparkwave.walletatease.core.sync

import android.content.ContentValues
import androidx.annotation.VisibleForTesting
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import com.sparkwave.walletatease.core.sync.tables.*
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
    private val adapter: SyncAdapter,
    private val quarantine: SyncQuarantineStore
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
     *
     * The push goes in chunks of [PUSH_CHUNK]. A chunk denied with PERMISSION_DENIED or
     * INVALID_ARGUMENT is retried one row at a time; a single row that is still rejected goes to
     * the quarantine (and is skipped until its local_rev changes), so one bad row never blocks the
     * ledger. The pull always runs after the push phase.
     *
     * Membership check (SHARED/TRIP only): when this run quarantined a row, or the pull was denied,
     * the engine asks the backend once whether the user still belongs to the ledger. A removed
     * member's unsynced rows are quarantined as REMOVED and the ledger is kept
     * ([SyncResult.RemovedWithUnsyncedChanges]); with no unsynced rows left the ledger is removed
     * ([SyncResult.RemovedFromLedger]). A failed membership query changes nothing.
     *
     * Self-heal (spec section 10): when the signed-in user's own PERSONAL ledger has its pull denied,
     * or its own `ledgers` row write denied with PERMISSION_DENIED (its cloud document was deleted),
     * the whole ledger is marked for re-upload ([markLedgerForReupload]) and the cycle runs once
     * more, at most once per ledger per app process. A denied sub-collection row while the pull
     * succeeds never triggers it.
     *
     * @param currentUid the signed-in uid. When set, a ledger row is only pushed by its owner and a
     *   VIEWER's rows are quarantined instead of pushed. Null skips both checks.
     * @return Result with counts or error
     */
    suspend fun syncLedger(ledgerId: String, currentUid: String? = null): SyncResult =
        syncPass(ledgerId, currentUid, allowSelfHeal = true)

    /** One sync cycle; [allowSelfHeal] is false for the self-heal's own second pass. */
    private suspend fun syncPass(ledgerId: String, currentUid: String?, allowSelfHeal: Boolean): SyncResult {
        val db = database.openHelper.writableDatabase
        val push = PushOutcome()

        return try {
            // 1. Push dirty rows (ledger table first, so a first-time create lands before its rows)
            val dirtyRecords = mutableListOf<Pair<SyncRecord, Long>>()
            for (table in tables) {
                dirtyRecords.addAll(table.dirty(db, ledgerId))
            }
            dirtyRecords.removeAll { (record, rev) ->
                quarantine.isQuarantined(record.ledgerId, record.collection, record.id, rev)
            }

            if (currentUid != null && dirtyRecords.isNotEmpty()) {
                applyOwnerAndViewerChecks(db, ledgerId, currentUid, dirtyRecords, push)
            }

            for (chunk in dirtyRecords.chunked(PUSH_CHUNK)) {
                if (!pushChunk(db, ledgerId, chunk, push)) break
            }
            push.failure?.let { return SyncResult.Error(it, push.quarantined) }

            // 2. Pull changes for each collection
            var pulledCount = 0

            val pullDenial = try {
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
                null
            } catch (e: com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException) {
                e
            }

            // Own personal ledger whose cloud copy is gone: re-upload it from the device, once.
            // Only a denied pull or a denied write of the ledger doc itself points at a missing doc;
            // a single denied row under a readable ledger does not.
            if (allowSelfHeal && (pullDenial != null || push.ledgerDocDenied)) {
                selfHeal(db, ledgerId, currentUid)?.let { return it }
            }

            // 3. A denied pull always ends in the membership decision.
            if (pullDenial != null) {
                return resolveDenial(db, ledgerId, pullDenial.message, pullDenied = true, quarantined = push.quarantined)
                    ?: SyncResult.Error("Temporary permission error: ${pullDenial.message}", push.quarantined)
            }

            // A network or session failure that cut the push short still reports as such, after the pull.
            when (push.interrupted) {
                Interruption.NETWORK -> return SyncResult.NetworkUnavailable(push.quarantined)
                Interruption.SESSION -> return SyncResult.SessionExpired(push.quarantined)
                null -> Unit
            }

            // Push denials only: check membership once; null means still a member (or PERSONAL).
            if (push.quarantined > 0) {
                resolveDenial(db, ledgerId, push.lastDenial, pullDenied = false, quarantined = push.quarantined)
                    ?.let { return it }
            }

            // Update last success timestamp
            updateLastSuccess(db, ledgerId)

            SyncResult.Success(push.pushed, pulledCount, push.quarantined)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException) {
            // Not from the push (its denials are handled row by row) nor the pull (caught above).
            SyncResult.Error("Permission denied: ${e.message}", push.quarantined)
        } catch (e: com.sparkwave.walletatease.core.sync.firestore.SessionExpiredException) {
            SyncResult.SessionExpired(push.quarantined)
        } catch (e: com.sparkwave.walletatease.core.sync.firestore.NetworkUnavailableException) {
            SyncResult.NetworkUnavailable(push.quarantined)
        } catch (e: Exception) {
            SyncResult.Error(e.message ?: "Unknown sync error", push.quarantined)
        }
    }

    /** Why a push phase was cut short; the pull still runs. */
    private enum class Interruption { NETWORK, SESSION }

    /** Running totals for one push phase. */
    private class PushOutcome {
        var pushed = 0
        /** Rows quarantined in this run, for any reason ("deniedAny" when above 0). */
        var quarantined = 0
        /** True when this run's write of the ledger's own `ledgers` row was PERMISSION_DENIED (a self-heal trigger). */
        var ledgerDocDenied = false
        /** Backend message of the last single-row denial, for error texts. */
        var lastDenial: String? = null
        /** Set when a one-by-one retry hit a network or session failure; the pull still runs. */
        var interrupted: Interruption? = null
        /** Set when the adapter answered [PushResult.Failure]; the sync stops with an error. */
        var failure: String? = null
    }

    /**
     * Owner check: a ledger row is pushed only by its owner (or for a PERSONAL ledger with a blank
     * owner); anyone else's dirty ledger row is marked clean without pushing.
     * Viewer check: on a SHARED/TRIP ledger where the local member row for [currentUid] is VIEWER,
     * every remaining row is quarantined as VIEWER and nothing is pushed. A missing member row is
     * not a viewer (the rules stay the final judge).
     */
    private fun applyOwnerAndViewerChecks(
        db: SupportSQLiteDatabase,
        ledgerId: String,
        currentUid: String,
        dirtyRecords: MutableList<Pair<SyncRecord, Long>>,
        push: PushOutcome
    ) {
        val ledger = db.query("SELECT type, owner_uid FROM ledgers WHERE id = ?", arrayOf(ledgerId)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) to cursor.getString(1) else null
        }
        val isPersonal = ledger?.first == "PERSONAL"
        val ownerUid = ledger?.second.orEmpty()
        val ownsLedger = ownerUid == currentUid || (isPersonal && ownerUid.isBlank())

        dirtyRecords.removeAll { (record, rev) ->
            val notOwned = record.collection == LedgersTable.collection && !ownsLedger
            if (notOwned) LedgersTable.markClean(db, record.ledgerId, record.id, rev)
            notOwned
        }

        if (isPersonal || dirtyRecords.isEmpty()) return
        val isViewer = db.query(
            "SELECT role FROM ledger_members WHERE ledger_id = ? AND uid = ? AND deleted = 0",
            arrayOf(ledgerId, currentUid)
        ).use { cursor -> cursor.moveToFirst() && cursor.getString(0) == "VIEWER" }
        if (!isViewer) return

        database.runInTransaction {
            for ((record, rev) in dirtyRecords) {
                quarantineRow(record, rev, QuarantineReason.VIEWER, "Read-only member")
                push.quarantined++
            }
        }
        push.lastDenial = "Read-only member"
        dirtyRecords.clear()
    }

    /**
     * Pushes one chunk. On a PERMISSION_DENIED or INVALID_ARGUMENT for the chunk, retries its rows
     * one by one and quarantines the rows that are still rejected on their own.
     * Network and session errors on the chunk itself propagate (no pull, as before); during the
     * one-by-one retry they stop the push phase and leave the rest dirty.
     * @return false when the push phase must stop
     */
    private suspend fun pushChunk(
        db: SupportSQLiteDatabase,
        ledgerId: String,
        chunk: List<Pair<SyncRecord, Long>>,
        push: PushOutcome
    ): Boolean {
        val result = try {
            adapter.push(ledgerId, chunk.map { it.first })
        } catch (e: com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException) {
            return pushOneByOne(db, ledgerId, chunk, push)
        } catch (e: com.sparkwave.walletatease.core.sync.firestore.InvalidArgumentException) {
            return pushOneByOne(db, ledgerId, chunk, push)
        }
        return handlePushResult(db, chunk, result, push)
    }

    private suspend fun pushOneByOne(
        db: SupportSQLiteDatabase,
        ledgerId: String,
        chunk: List<Pair<SyncRecord, Long>>,
        push: PushOutcome
    ): Boolean {
        for (row in chunk) {
            val (record, rev) = row
            val result = try {
                adapter.push(ledgerId, listOf(record))
            } catch (e: com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException) {
                quarantineRow(record, rev, QuarantineReason.PERMISSION_DENIED, e.message)
                push.quarantined++
                if (record.collection == LedgersTable.collection && record.id == ledgerId) push.ledgerDocDenied = true
                push.lastDenial = e.message
                continue
            } catch (e: com.sparkwave.walletatease.core.sync.firestore.InvalidArgumentException) {
                quarantineRow(record, rev, QuarantineReason.INVALID, e.message)
                push.quarantined++
                push.lastDenial = e.message
                continue
            } catch (e: com.sparkwave.walletatease.core.sync.firestore.NetworkUnavailableException) {
                push.interrupted = Interruption.NETWORK
                return false
            } catch (e: com.sparkwave.walletatease.core.sync.firestore.SessionExpiredException) {
                push.interrupted = Interruption.SESSION
                return false
            }
            if (!handlePushResult(db, listOf(row), result, push)) return false
        }
        return true
    }

    /** Marks an accepted chunk clean and releases its quarantine entries. */
    private fun handlePushResult(
        db: SupportSQLiteDatabase,
        rows: List<Pair<SyncRecord, Long>>,
        result: PushResult,
        push: PushOutcome
    ): Boolean = when (result) {
        is PushResult.Success -> {
            push.pushed += result.recordsPushed
            database.runInTransaction {
                for ((record, rev) in rows) {
                    // Mark clean only if local_rev hasn't changed
                    tables.first { it.collection == record.collection }.markClean(db, record.ledgerId, record.id, rev)
                    quarantine.release(record.ledgerId, record.collection, record.id)
                }
            }
            true
        }
        is PushResult.PartialSuccess -> {
            // No per-record success info: mark none clean, they retry on the next sync.
            push.pushed += result.recordsPushed
            true
        }
        is PushResult.Failure -> {
            push.failure = result.error
            false
        }
    }

    private fun quarantineRow(record: SyncRecord, rev: Long, reason: QuarantineReason, detail: String?) {
        quarantine.put(
            QuarantineEntry(
                ledgerId = record.ledgerId,
                collection = record.collection,
                rowId = record.id,
                localRev = rev,
                reason = reason,
                detail = detail,
                rejectedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Membership decision after a denial (Finding 8, F3). Membership is checked first; local
     * unsynced rows never block the decision, they go to the quarantine as REMOVED instead.
     *
     * @param message backend message of the denial, for error texts
     * @param pullDenied true when the pull itself was denied; false for push denials only
     * @return null when the sync should carry on as a success (still a member after push denials
     *   only, or a PERSONAL ledger with push denials only); otherwise the result of this run
     */
    private suspend fun resolveDenial(
        db: SupportSQLiteDatabase,
        ledgerId: String,
        message: String?,
        pullDenied: Boolean,
        quarantined: Int
    ): SyncResult? {
        val ledgerType = db.query("SELECT type FROM ledgers WHERE id = ?", arrayOf(ledgerId)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
        if (ledgerType == null) {
            return if (pullDenied) SyncResult.Error("Ledger not found: $ledgerId", quarantined) else null
        }

        // Personal ledger: never check membership, never delete.
        if (ledgerType == "PERSONAL") {
            return if (pullDenied) SyncResult.Error("Permission denied for personal ledger", quarantined) else null
        }

        // Only a successful answer that leaves this ledger out proves the user was removed; a failed
        // query proves nothing, so nothing changes.
        val remoteLedgers = try {
            adapter.ledgersForCurrentUser()
        } catch (verifyException: kotlin.coroutines.cancellation.CancellationException) {
            throw verifyException
        } catch (verifyException: Exception) {
            return SyncResult.Error("Cannot verify ledger membership: ${verifyException.message}", quarantined)
        }
        if (remoteLedgers.any { it.id == ledgerId }) {
            // Still a member: the denial was for these rows only, or transient.
            return if (pullDenied) SyncResult.Error("Temporary permission error: $message", quarantined) else null
        }

        // Never synced: a denial means the ledger can't be created, not that the user was removed.
        val hasBeenSynced = db.query(
            "SELECT last_success_at FROM sync_state WHERE ledger_id = ? AND collection = 'ledgers'",
            arrayOf(ledgerId)
        ).use { cursor ->
            cursor.moveToFirst() && cursor.getLong(0) > 0
        }
        if (!hasBeenSynced) {
            return SyncResult.Error("Cannot access ledger: $message", quarantined)
        }

        // Confirmed removal. Unsynced rows would be lost with the ledger: keep it and quarantine them.
        val unsynced = database.runInTransaction<Int> { quarantineRemoved(db, ledgerId) }
        if (unsynced > 0) return SyncResult.RemovedWithUnsyncedChanges(ledgerId, unsynced)

        // Nothing unsynced left (all discarded): hard-delete all rows including splits and settlements.
        beforeRemovalTransaction?.invoke()
        try {
            // Re-checked inside the delete transaction: a local write since the check above keeps the ledger.
            val lateUnsynced = database.runInTransaction<Int> {
                val dirtyNow = quarantineRemoved(db, ledgerId)
                if (dirtyNow > 0) return@runInTransaction dirtyNow
                db.execSQL("DELETE FROM entry_splits WHERE entry_id IN (SELECT id FROM entries WHERE ledger_id = ?)", arrayOf(ledgerId))
                db.execSQL("DELETE FROM entries WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM categories WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM recurring WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM budgets WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM settlements WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM ledger_members WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM ledgers WHERE id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM sync_state WHERE ledger_id = ?", arrayOf(ledgerId))
                db.execSQL("DELETE FROM sync_quarantine WHERE ledger_id = ?", arrayOf(ledgerId))
                0
            }
            if (lateUnsynced > 0) return SyncResult.RemovedWithUnsyncedChanges(ledgerId, lateUnsynced)
            return SyncResult.RemovedFromLedger(ledgerId)
        } catch (deleteException: Exception) {
            return SyncResult.Error("Failed to remove ledger: ${deleteException.message}", quarantined)
        }
    }

    /** Test seam: runs right before the ledger-removal transaction. */
    @VisibleForTesting
    internal var beforeRemovalTransaction: (() -> Unit)? = null

    /**
     * For a removed member, inside the caller's transaction: relabels the ledger's quarantine
     * entries REMOVED and quarantines every dirty row not already quarantined at its rev.
     * @return the dirty row count (0 means nothing was quarantined and the ledger may go)
     */
    private fun quarantineRemoved(db: SupportSQLiteDatabase, ledgerId: String): Int {
        val dirtyRows = tables.flatMap { it.dirty(db, ledgerId) }
        val unsynced = dirtyCount(ledgerId)
        if (unsynced == 0) return 0
        quarantine.relabel(ledgerId, QuarantineReason.REMOVED)
        for ((record, rev) in dirtyRows) {
            if (!quarantine.isQuarantined(record.ledgerId, record.collection, record.id, rev)) {
                quarantineRow(record, rev, QuarantineReason.REMOVED, "Removed from ledger")
            }
        }
        return unsynced
    }

    /** Own personal ledgers whose self-heal pass completed in this app process (spec section 10). */
    private val reuploadedThisProcess: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Self-heals running right now; keeps two concurrent cycles from re-uploading the same ledger. */
    private val selfHealInFlight: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Re-uploads the signed-in user's own PERSONAL ledger (`id == currentUid`,
     * `owner_uid == currentUid`) after a permission denial, and runs one more cycle.
     *
     * The once-per-process guard is consumed only when that cycle actually ran: if marking the rows
     * fails, or the cycle is cut short by the network or an expired session, a later sync may try
     * again.
     * @return the second cycle's result, or null to carry on with the normal denial handling
     */
    private suspend fun selfHeal(db: SupportSQLiteDatabase, ledgerId: String, currentUid: String?): SyncResult? {
        if (currentUid.isNullOrBlank() || ledgerId != currentUid || ledgerId in reuploadedThisProcess) return null
        val ownPersonal = db.query("SELECT type, owner_uid FROM ledgers WHERE id = ?", arrayOf(ledgerId)).use { cursor ->
            cursor.moveToFirst() && cursor.getString(0) == "PERSONAL" && cursor.getString(1) == currentUid
        }
        if (!ownPersonal || !selfHealInFlight.add(ledgerId)) return null
        try {
            try {
                markLedgerForReupload(ledgerId)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                return null
            }
            val result = syncPass(ledgerId, currentUid, allowSelfHeal = false)
            if (result !is SyncResult.NetworkUnavailable && result !is SyncResult.SessionExpired) {
                reuploadedThisProcess.add(ledgerId)
            }
            return result
        } finally {
            selfHealInFlight.remove(ledgerId)
        }
    }

    /**
     * Personal ledger self-heal (spec section 10), one transaction: the ledger row and every row of
     * the ledger in all synced tables become dirty with `local_rev + 1` (values and `updated_at`
     * untouched), the ledger's quarantine entries are released, and its pull cursors go back to 0.
     * The next push then sends the ledger doc first, which recreates it, then its rows.
     */
    internal fun markLedgerForReupload(ledgerId: String) {
        val db = database.openHelper.writableDatabase
        database.runInTransaction {
            for (table in tables) {
                val key = if (table.collection == LedgersTable.collection) "id" else "ledger_id"
                db.execSQL(
                    "UPDATE ${tableNameForCollection(table.collection)} SET dirty = 1, local_rev = local_rev + 1 WHERE $key = ?",
                    arrayOf(ledgerId)
                )
            }
            quarantine.release(ledgerId = ledgerId)
            db.execSQL("UPDATE sync_state SET cursor_ms = 0 WHERE ledger_id = ?", arrayOf(ledgerId))
        }
    }

    /**
     * Discards one quarantined row (spec section 5.3), in one transaction, so the device matches the
     * cloud again without knowing whether the row ever reached it:
     * - a sub-collection row (and an entry's `entry_splits`) is hard-deleted; the next pull
     *   re-inserts the cloud version if one exists, and a change that only lived here stays gone;
     * - the `ledgers` row is never deleted: it is marked clean, so the pull restores the cloud copy.
     *
     * Either way the quarantine entry is deleted and the pull cursor of ([ledgerId], [collection])
     * goes back to 0. A `REMOVED` row follows the same rules: its pull is denied, so nothing comes
     * back, and once nothing dirty is left the next sync removes the ledger.
     *
     * A row edited again after it was quarantined (its `local_rev` is above the entry's) is kept:
     * only the entry is released, so the newer edit is pushed.
     */
    fun discard(ledgerId: String, collection: String, rowId: String) {
        val db = database.openHelper.writableDatabase
        val table = tableNameForCollection(collection)
        val keyWhere = when (collection) {
            LedgersTable.collection -> "id = ?"
            BudgetsTable.collection -> "ledger_id = ? AND category_id = ?"
            else -> "ledger_id = ? AND id = ?"
        }
        val keyArgs: Array<Any> = if (collection == LedgersTable.collection) arrayOf(rowId) else arrayOf(ledgerId, rowId)
        database.runInTransaction {
            val quarantinedRev = quarantine.entries(ledgerId)
                .firstOrNull { it.collection == collection && it.rowId == rowId }?.localRev
            val currentRev = db.query("SELECT local_rev FROM $table WHERE $keyWhere", keyArgs).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
            if (quarantinedRev != null && currentRev != null && currentRev > quarantinedRev) {
                quarantine.release(ledgerId, collection, rowId)
                return@runInTransaction
            }
            when (collection) {
                LedgersTable.collection ->
                    db.execSQL("UPDATE ledgers SET dirty = 0 WHERE id = ?", arrayOf(rowId))
                EntriesTable.collection -> {
                    db.execSQL(
                        "DELETE FROM entry_splits WHERE entry_id IN (SELECT id FROM entries WHERE ledger_id = ? AND id = ?)",
                        arrayOf(ledgerId, rowId)
                    )
                    db.execSQL("DELETE FROM entries WHERE ledger_id = ? AND id = ?", arrayOf(ledgerId, rowId))
                }
                // A budget's row id is its category id.
                BudgetsTable.collection ->
                    db.execSQL("DELETE FROM budgets WHERE ledger_id = ? AND category_id = ?", arrayOf(ledgerId, rowId))
                else ->
                    db.execSQL("DELETE FROM $table WHERE ledger_id = ? AND id = ?", arrayOf(ledgerId, rowId))
            }
            quarantine.release(ledgerId, collection, rowId)
            db.execSQL(
                "UPDATE sync_state SET cursor_ms = 0 WHERE ledger_id = ? AND collection = ?",
                arrayOf(ledgerId, collection)
            )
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

    companion object {
        /** Rows per push call; matches Firestore's batch limit. */
        const val PUSH_CHUNK = 500
    }
}

/**
 * Result of a sync operation.
 * Finding 13: Typed results instead of error string matching.
 */
internal sealed interface SyncResult {
    /** [quarantined]: rows this run put in the quarantine, on every path that can quarantine. */
    data class Success(val pushed: Int, val pulled: Int, val quarantined: Int = 0) : SyncResult
    data class Error(val message: String, val quarantined: Int = 0) : SyncResult
    data class RemovedFromLedger(val ledgerId: String) : SyncResult
    /** Removed from a SHARED/TRIP ledger; its [unsynced] dirty rows are quarantined as REMOVED and the ledger is kept. */
    data class RemovedWithUnsyncedChanges(val ledgerId: String, val unsynced: Int) : SyncResult
    data class SessionExpired(val quarantined: Int = 0) : SyncResult
    data class NetworkUnavailable(val quarantined: Int = 0) : SyncResult
}

private const val CURSOR_OVERLAP_MS = 30_000L
