package com.sparkwave.walletatease.core.sync.tables

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.SyncTable
import kotlinx.serialization.json.*
import java.time.Instant

/**
 * SyncTable for the recurring table.
 */
internal object RecurringTable : SyncTable {
    override val collection = "recurring"

    override fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>> {
        val result = mutableListOf<Pair<SyncRecord, Long>>()
        db.query("""
            SELECT id, ledger_id, cents, category_id, note, start_date, frequency, active,
                   end_date, income, effective_on,
                   created_at, updated_at, updated_by, deleted, local_rev
            FROM recurring
            WHERE ledger_id = ? AND dirty = 1
        """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
            while (cursor.moveToNext()) {
                val ruleId = cursor.getString(0)
                val payload = buildJsonObject {
                    put("cents", cursor.getLong(2))
                    put("categoryId", cursor.getString(3))
                    put("note", cursor.getString(4))
                    put("startDate", cursor.getString(5))
                    put("frequency", cursor.getString(6))
                    put("active", cursor.getInt(7) == 1)
                    cursor.getString(8)?.let { put("endDate", it) }
                    put("income", cursor.getInt(9) == 1)
                    cursor.getString(10)?.let { put("effectiveOn", it) }
                    put("createdAt", cursor.getLong(11))
                }
                val record = SyncRecord(
                    collection = collection,
                    ledgerId = ledgerId,
                    id = ruleId,
                    updatedAt = cursor.getLong(12),
                    updatedBy = cursor.getString(13),
                    deleted = cursor.getInt(14) == 1,
                    payload = payload
                )
                val localRev = cursor.getLong(15)
                result.add(record to localRev)
            }
        }
        return result
    }

    override fun apply(db: SupportSQLiteDatabase, record: SyncRecord) {
        // Check if local row exists and apply LWW rule
        db.query("""
            SELECT updated_at, updated_by, dirty
            FROM recurring
            WHERE id = ?
        """.trimIndent(), arrayOf(record.id)).use { cursor ->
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
            put("id", record.id)
            put("ledger_id", record.ledgerId)
            put("cents", record.payload["cents"]?.jsonPrimitive?.long ?: 0)
            put("category_id", record.payload["categoryId"]?.jsonPrimitive?.content)
            put("note", record.payload["note"]?.jsonPrimitive?.content ?: "")
            put("start_date", record.payload["startDate"]?.jsonPrimitive?.content)
            put("frequency", record.payload["frequency"]?.jsonPrimitive?.content)
            put("active", if (record.payload["active"]?.jsonPrimitive?.boolean == true) 1 else 0)
            put("end_date", record.payload["endDate"]?.jsonPrimitive?.contentOrNull)
            put("income", if (record.payload["income"]?.jsonPrimitive?.boolean == true) 1 else 0)
            put("effective_on", record.payload["effectiveOn"]?.jsonPrimitive?.contentOrNull)
            put("created_at", record.payload["createdAt"]?.jsonPrimitive?.long ?: Instant.now().toEpochMilli())
            put("updated_at", record.updatedAt)
            put("updated_by", record.updatedBy)
            put("deleted", if (record.deleted) 1 else 0)
            put("dirty", 0)
        }

        db.insert("recurring", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    // Finding 4: Add ledger_id scope for consistency
    override fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        db.execSQL("""
            UPDATE recurring
            SET dirty = 0
            WHERE ledger_id = ? AND id = ? AND local_rev = ?
        """.trimIndent(), arrayOf(ledgerId, id, rev))
    }
}
