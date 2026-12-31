package com.sparkwave.walletatease.core.sync.quarantine

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.InvalidationTracker
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.ui.expenseMoney
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reason a sync row was rejected and quarantined (persisted keys, never localized).
 */
internal enum class QuarantineReason {
    PERMISSION_DENIED,
    INVALID,
    VIEWER,
    REMOVED
}

/**
 * A single quarantined row (dead-letter entry).
 */
internal data class QuarantineEntry(
    val ledgerId: String,
    val collection: String,
    val rowId: String,
    val localRev: Long,
    val reason: QuarantineReason,
    val detail: String?,
    val rejectedAt: Long
)

/**
 * A quarantined row as the Couldn't sync page shows it. [title] and [ledgerName] are blank when
 * the row or its ledger is gone from this device; the page shows a fallback label then.
 */
internal data class QuarantineItem(
    val entry: QuarantineEntry,
    val title: String,
    val ledgerName: String
)

/**
 * Store for sync_quarantine table: a dead-letter list for permanently rejected writes.
 * Rows in quarantine are skipped on the next sync cycle unless edited or retried.
 */
@Singleton
internal class SyncQuarantineStore @Inject constructor(
    private val database: ExpenseDatabase
) {
    private val writableDatabase get() = database.openHelper.writableDatabase

    /**
     * Insert or replace a quarantine entry.
     */
    fun put(entry: QuarantineEntry) {
        writableDatabase.insert(
            "sync_quarantine",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
                put("ledger_id", entry.ledgerId)
                put("collection", entry.collection)
                put("row_id", entry.rowId)
                put("local_rev", entry.localRev)
                put("reason", entry.reason.name)
                put("detail", entry.detail)
                put("rejected_at", entry.rejectedAt)
            }
        )
    }

    /**
     * Returns true if a quarantine entry exists with the same local_rev.
     * A higher local_rev (the row was edited since rejection) returns false.
     */
    fun isQuarantined(ledgerId: String, collection: String, rowId: String, localRev: Long): Boolean {
        val cursor = writableDatabase.query(
            "SELECT 1 FROM sync_quarantine WHERE ledger_id = ? AND collection = ? AND row_id = ? AND local_rev = ?",
            arrayOf(ledgerId, collection, rowId, localRev.toString())
        )
        return cursor.use { it.moveToFirst() }
    }

    /**
     * Returns all quarantine entries for the given ledger, or all if ledgerId is null.
     */
    fun entries(ledgerId: String? = null): List<QuarantineEntry> {
        val (sql, args) = if (ledgerId != null) {
            "SELECT ledger_id, collection, row_id, local_rev, reason, detail, rejected_at FROM sync_quarantine WHERE ledger_id = ? ORDER BY rejected_at" to arrayOf(ledgerId)
        } else {
            "SELECT ledger_id, collection, row_id, local_rev, reason, detail, rejected_at FROM sync_quarantine ORDER BY rejected_at" to emptyArray()
        }

        val cursor = writableDatabase.query(sql, args)
        return cursor.use {
            val entries = mutableListOf<QuarantineEntry>()
            while (it.moveToNext()) {
                entries.add(
                    QuarantineEntry(
                        ledgerId = it.getString(0),
                        collection = it.getString(1),
                        rowId = it.getString(2),
                        localRev = it.getLong(3),
                        reason = QuarantineReason.valueOf(it.getString(4)),
                        detail = it.getString(5),
                        rejectedAt = it.getLong(6)
                    )
                )
            }
            entries
        }
    }

    /**
     * Returns the total number of quarantine entries.
     */
    fun count(): Int {
        val cursor = writableDatabase.query("SELECT COUNT(*) FROM sync_quarantine", emptyArray())
        return cursor.use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    /**
     * Observes the total count of quarantine entries.
     * Emits whenever the sync_quarantine table is modified.
     */
    fun observeCount(): Flow<Int> {
        return database.invalidationTracker.createFlow("sync_quarantine")
            .map { count() }
    }

    /**
     * Changes the reason of the given ledger's quarantine entries. Entries that already have
     * [reason] are left alone, so a repeated call rewrites nothing (and wakes no observers).
     */
    fun relabel(ledgerId: String, reason: QuarantineReason) {
        writableDatabase.execSQL(
            "UPDATE sync_quarantine SET reason = ? WHERE ledger_id = ? AND reason != ?",
            arrayOf(reason.name, ledgerId, reason.name)
        )
    }

    /**
     * Describes [entry] for the Couldn't sync page. Reads the database: call it off the main thread.
     * Title: an entry is "<category> · <money>", a member its display name (else its email), a
     * category its name, a budget or recurring rule its category, a settlement its amount and a
     * ledger its name. A missing row gives a blank title, a missing ledger a blank ledger name.
     */
    fun describe(entry: QuarantineEntry): QuarantineItem {
        val ledgerName = text("SELECT name FROM ledgers WHERE id = ?", entry.ledgerId).orEmpty()
        val keys = arrayOf(entry.ledgerId, entry.rowId)
        val title = when (entry.collection) {
            "ledgers" -> text("SELECT name FROM ledgers WHERE id = ?", entry.rowId)
            "members" -> text(
                "SELECT COALESCE(NULLIF(display_name, ''), email_lower) FROM ledger_members WHERE ledger_id = ? AND id = ?",
                *keys
            )
            "categories" -> text("SELECT name FROM categories WHERE ledger_id = ? AND id = ?", *keys)
            "budgets" -> categoryName(entry.ledgerId, entry.rowId)
                ?: text("SELECT category_id FROM budgets WHERE ledger_id = ? AND category_id = ?", *keys)
            "recurring" -> rowCategory("recurring", entry)
            "settlements" -> text("SELECT cents FROM settlements WHERE ledger_id = ? AND id = ?", *keys)
                ?.toLongOrNull()?.let { expenseMoney(BigDecimal(it)) }
            "entries" -> writableDatabase.query(
                "SELECT e.cents, c.name FROM entries e LEFT JOIN categories c ON c.ledger_id = e.ledger_id AND c.id = e.category_id " +
                    "WHERE e.ledger_id = ? AND e.id = ?",
                keys
            ).use { cursor ->
                if (!cursor.moveToFirst()) null else {
                    val money = expenseMoney(BigDecimal(cursor.getLong(0)))
                    val category = if (cursor.isNull(1)) null else cursor.getString(1)
                    if (category.isNullOrBlank()) money else "$category · $money"
                }
            }
            else -> null
        }
        return QuarantineItem(entry, title.orEmpty(), ledgerName)
    }

    /** The category name of a recurring rule, or its category id when that category is gone. */
    private fun rowCategory(table: String, entry: QuarantineEntry): String? {
        val categoryId = text("SELECT category_id FROM $table WHERE ledger_id = ? AND id = ?", entry.ledgerId, entry.rowId)
            ?: return null
        return categoryName(entry.ledgerId, categoryId) ?: categoryId
    }

    private fun categoryName(ledgerId: String, categoryId: String): String? =
        text("SELECT name FROM categories WHERE ledger_id = ? AND id = ?", ledgerId, categoryId)

    private fun text(sql: String, vararg args: String): String? =
        writableDatabase.query(sql, args).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }

    /**
     * Deletes quarantine entries matching the given filters.
     * All nulls clears everything.
     */
    fun release(ledgerId: String? = null, collection: String? = null, rowId: String? = null) {
        val whereParts = mutableListOf<String>()
        val whereArgs = mutableListOf<String>()

        if (ledgerId != null) {
            whereParts.add("ledger_id = ?")
            whereArgs.add(ledgerId)
        }
        if (collection != null) {
            whereParts.add("collection = ?")
            whereArgs.add(collection)
        }
        if (rowId != null) {
            whereParts.add("row_id = ?")
            whereArgs.add(rowId)
        }

        val sql = if (whereParts.isEmpty()) {
            "DELETE FROM sync_quarantine"
        } else {
            "DELETE FROM sync_quarantine WHERE ${whereParts.joinToString(" AND ")}"
        }

        writableDatabase.execSQL(sql, whereArgs.toTypedArray())
    }
}
