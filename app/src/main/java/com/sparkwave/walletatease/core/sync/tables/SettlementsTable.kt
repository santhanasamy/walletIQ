package com.sparkwave.walletatease.core.sync.tables

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.SyncTable
import kotlinx.serialization.json.*
import java.time.Instant

/**
 * SyncTable for the settlements table (trip-only feature, Plan 3).
 */
internal object SettlementsTable : SyncTable {
    override val collection = "settlements"

    override fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>> {
        val result = mutableListOf<Pair<SyncRecord, Long>>()
        db.query("""
            SELECT id, ledger_id, from_member_id, to_member_id, cents, date, note,
                   created_at, updated_at, updated_by, deleted, local_rev
            FROM settlements
            WHERE ledger_id = ? AND dirty = 1
        """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
            while (cursor.moveToNext()) {
                val settlementId = cursor.getString(0)
                val payload = buildJsonObject {
                    put("fromMemberId", cursor.getString(2))
                    put("toMemberId", cursor.getString(3))
                    put("cents", cursor.getLong(4))
                    put("date", cursor.getString(5))
                    put("note", cursor.getString(6))
                    put("createdAt", cursor.getLong(7))
                }
                val record = SyncRecord(
                    collection = collection,
                    ledgerId = ledgerId,
                    id = settlementId,
                    updatedAt = cursor.getLong(8),
                    updatedBy = cursor.getString(9),
                    deleted = cursor.getInt(10) == 1,
                    payload = payload
                )
                val localRev = cursor.getLong(11)
                result.add(record to localRev)
            }
        }
        return result
    }

    override fun apply(db: SupportSQLiteDatabase, record: SyncRecord) {
        // Check if local row exists and apply LWW rule
        db.query("""
            SELECT updated_at, updated_by, dirty
            FROM settlements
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
            put("from_member_id", record.payload["fromMemberId"]?.jsonPrimitive?.content)
            put("to_member_id", record.payload["toMemberId"]?.jsonPrimitive?.content)
            put("cents", record.payload["cents"]?.jsonPrimitive?.long ?: 0)
            put("date", record.payload["date"]?.jsonPrimitive?.content)
            put("note", record.payload["note"]?.jsonPrimitive?.content ?: "")
            put("created_at", record.payload["createdAt"]?.jsonPrimitive?.long ?: Instant.now().toEpochMilli())
            put("updated_at", record.updatedAt)
            put("updated_by", record.updatedBy)
            put("deleted", if (record.deleted) 1 else 0)
            put("dirty", 0)
        }

        db.insert("settlements", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    // Finding 4: Add ledger_id scope for consistency
    override fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        db.execSQL("""
            UPDATE settlements
            SET dirty = 0
            WHERE ledger_id = ? AND id = ? AND local_rev = ?
        """.trimIndent(), arrayOf(ledgerId, id, rev))
    }
}
