package com.sparkwave.walletatease.core.data

import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Personal ledger id adoption.
 * Re-keys `local-personal` → uid at first unlock with an account, and old uid → new uid on rebind.
 * Idempotent and safe to call from any thread: all database work runs on [Dispatchers.IO].
 */
@Singleton
internal class LedgerOwnership @Inject constructor(
    private val database: ExpenseDatabase,
    private val activeLedgerStore: ActiveLedgerStore
) {
    /**
     * Adopt the personal ledger id from "local-personal" to the user's uid.
     * Called at unlock with an account (SignInViewModel) and when sync is enabled (SyncController).
     */
    suspend fun adopt(uid: String) {
        if (uid.isEmpty()) return
        rekey(ActiveLedgerStore.DEFAULT_LEDGER_ID, uid)
    }

    /** The current personal ledger id (`local-personal` or a uid), or null if there is none. */
    suspend fun getPersonalLedgerId(): String? = withContext(Dispatchers.IO) {
        database.openHelper.readableDatabase.query(
            "SELECT id FROM ledgers WHERE type = 'PERSONAL' AND deleted = 0 LIMIT 1",
            emptyArray()
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    /** Re-key the personal ledger when the account was deleted and recreated (same verified email, new uid). */
    suspend fun rebind(oldUid: String, newUid: String) {
        if (oldUid.isEmpty() || newUid.isEmpty() || oldUid == newUid) return
        rekey(oldUid, newUid)
    }

    private suspend fun rekey(from: String, to: String) {
        val moved = withContext(Dispatchers.IO) {
            val db = database.openHelper.writableDatabase
            val exists = db.query("SELECT COUNT(*) FROM ledgers WHERE id = ?", arrayOf(from)).use {
                it.moveToFirst() && it.getLong(0) > 0
            }
            if (!exists) return@withContext false
            val target = db.query("SELECT COUNT(*) FROM ledgers WHERE id = ?", arrayOf(to)).use {
                it.moveToFirst() && it.getLong(0) > 0
            }
            if (target) return@withContext false // already adopted; never merge two ledgers silently
            database.runInTransaction {
                db.execSQL(
                    "UPDATE ledgers SET id = ?, owner_uid = ?, dirty = 1, local_rev = local_rev + 1 WHERE id = ?",
                    arrayOf(to, to, from)
                )
                for (table in SCOPED_TABLES) {
                    db.execSQL("UPDATE $table SET ledger_id = ? WHERE ledger_id = ?", arrayOf(to, from))
                    db.execSQL(
                        "UPDATE $table SET dirty = 1, local_rev = local_rev + 1 WHERE ledger_id = ?",
                        arrayOf(to)
                    )
                }
                // Cursors belonged to the old id; start the new id's sync from scratch.
                db.execSQL("DELETE FROM sync_state WHERE ledger_id = ?", arrayOf(from))
                // Every row was bumped above, so no old entry can match again: drop them.
                db.execSQL("DELETE FROM sync_quarantine WHERE ledger_id = ?", arrayOf(from))
            }
            true
        }
        if (moved && activeLedgerStore.activeLedgerId.value == from) activeLedgerStore.selectLedger(to)
    }

    private companion object {
        val SCOPED_TABLES = listOf("ledger_members", "categories", "entries", "recurring", "budgets", "settlements")
    }
}
