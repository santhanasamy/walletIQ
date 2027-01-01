package com.sparkwave.walletatease.core.sync.tables

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.SyncTable
import kotlinx.serialization.json.*
import java.time.Instant

/**
 * SyncTable for the budgets table.
 */
internal object BudgetsTable : SyncTable {
    override val collection = "budgets"

    override fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>> {
        val result = mutableListOf<Pair<SyncRecord, Long>>()
        db.query("""
            SELECT ledger_id, category_id, cents,
                   created_at, updated_at, updated_by, deleted, local_rev
            FROM budgets
            WHERE ledger_id = ? AND dirty = 1
        """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
            while (cursor.moveToNext()) {
                val categoryId = cursor.getString(1)
                val payload = buildJsonObject {
                    put("categoryId", categoryId)
                    put("cents", cursor.getLong(2))
                    put("createdAt", cursor.getLong(3))
                }
                val record = SyncRecord(
                    collection = collection,
                    ledgerId = ledgerId,
                    id = categoryId,  // budget id is the category_id
                    updatedAt = cursor.getLong(4),
                    updatedBy = cursor.getString(5),
                    deleted = cursor.getInt(6) == 1,
                    payload = payload
                )
                val localRev = cursor.getLong(7)
                result.add(record to localRev)
            }
        }
        return result
    }

    override fun apply(db: SupportSQLiteDatabase, record: SyncRecord) {
        // Check if local row exists and apply LWW rule
        db.query("""
            SELECT updated_at, updated_by, dirty
            FROM budgets
            WHERE ledger_id = ? AND category_id = ?
        """.trimIndent(), arrayOf(record.ledgerId, record.id)).use { cursor ->
            if (cursor.moveToFirst()) {
                val localUpdatedAt = cursor.getLong(0)
                val localUpdatedBy = cursor.getString(1)
                val localDirty = cursor.getInt(2) == 1

                if (localDirty) {
                    if (localUpdatedAt > record.updatedAt) return
                    if (localUpdatedAt == record.updatedAt && localUpdatedBy > record.updatedBy) return
                }
            }
        }

        // Apply the record
        val values = ContentValues().apply {
            put("ledger_id", record.ledgerId)
            put("category_id", record.id)
            put("cents", record.payload["cents"]?.jsonPrimitive?.long ?: 0)
            put("created_at", record.payload["createdAt"]?.jsonPrimitive?.long ?: Instant.now().toEpochMilli())
            put("updated_at", record.updatedAt)
            put("updated_by", record.updatedBy)
            put("deleted", if (record.deleted) 1 else 0)
            put("dirty", 0)
        }

        db.insert("budgets", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    // Finding 4: Scope by ledger_id since built-in category_ids repeat across ledgers
    override fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        db.execSQL("""
            UPDATE budgets
            SET dirty = 0
            WHERE ledger_id = ? AND category_id = ? AND local_rev = ?
        """.trimIndent(), arrayOf(ledgerId, id, rev))
    }
}
