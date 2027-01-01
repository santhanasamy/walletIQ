package com.sparkwave.walletatease.core.sync.tables

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.SyncTable
import kotlinx.serialization.json.*
import java.time.Instant

/**
 * SyncTable for the entries table.
 * Entries embed their splits in the payload as an array (splits are not synced separately).
 */
internal object EntriesTable : SyncTable {
    override val collection = "entries"

    override fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>> {
        val result = mutableListOf<Pair<SyncRecord, Long>>()
        db.query("""
            SELECT id, ledger_id, cents, category_id, note, description, date, income,
                   recurring_id, occurrence_date, paid_by_member_id, split_mode,
                   created_at, updated_at, updated_by, deleted, local_rev
            FROM entries
            WHERE ledger_id = ? AND dirty = 1
        """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
            while (cursor.moveToNext()) {
                val entryId = cursor.getString(0)

                // Read splits for this entry
                val splits = mutableListOf<JsonObject>()
                db.query("""
                    SELECT member_id, share_cents, share_weight
                    FROM entry_splits
                    WHERE entry_id = ?
                """.trimIndent(), arrayOf(entryId)).use { splitCursor ->
                    while (splitCursor.moveToNext()) {
                        splits.add(buildJsonObject {
                            put("memberId", splitCursor.getString(0))
                            put("shareCents", splitCursor.getLong(1))
                            put("shareWeight", splitCursor.getInt(2))
                        })
                    }
                }

                val payload = buildJsonObject {
                    put("cents", cursor.getLong(2))
                    put("categoryId", cursor.getString(3))
                    put("note", cursor.getString(4))
                    put("description", cursor.getString(5))
                    put("date", cursor.getString(6))
                    put("income", cursor.getInt(7) == 1)
                    cursor.getString(8)?.let { put("recurringId", it) }
                    cursor.getString(9)?.let { put("occurrenceDate", it) }
                    cursor.getString(10)?.let { put("paidByMemberId", it) }
                    put("splitMode", cursor.getString(11))
                    put("splits", JsonArray(splits))
                    put("createdAt", cursor.getLong(12))
                }
                val record = SyncRecord(
                    collection = collection,
                    ledgerId = ledgerId,
                    id = entryId,
                    updatedAt = cursor.getLong(13),
                    updatedBy = cursor.getString(14),
                    deleted = cursor.getInt(15) == 1,
                    payload = payload
                )
                val localRev = cursor.getLong(16)
                result.add(record to localRev)
            }
        }
        return result
    }

    override fun apply(db: SupportSQLiteDatabase, record: SyncRecord) {
        // Check if local row exists and apply LWW rule
        db.query("""
            SELECT updated_at, updated_by, dirty
            FROM entries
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

        // Apply the entry
        val values = ContentValues().apply {
            put("id", record.id)
            put("ledger_id", record.ledgerId)
            put("cents", record.payload["cents"]?.jsonPrimitive?.long ?: 0)
            put("category_id", record.payload["categoryId"]?.jsonPrimitive?.content)
            put("note", record.payload["note"]?.jsonPrimitive?.content ?: "")
            put("description", record.payload["description"]?.jsonPrimitive?.content ?: "")
            put("date", record.payload["date"]?.jsonPrimitive?.content)
            put("income", if (record.payload["income"]?.jsonPrimitive?.boolean == true) 1 else 0)
            put("recurring_id", record.payload["recurringId"]?.jsonPrimitive?.contentOrNull)
            put("occurrence_date", record.payload["occurrenceDate"]?.jsonPrimitive?.contentOrNull)
            put("paid_by_member_id", record.payload["paidByMemberId"]?.jsonPrimitive?.contentOrNull)
            put("split_mode", record.payload["splitMode"]?.jsonPrimitive?.content ?: "NONE")
            put("created_at", record.payload["createdAt"]?.jsonPrimitive?.long ?: Instant.now().toEpochMilli())
            put("updated_at", record.updatedAt)
            put("updated_by", record.updatedBy)
            put("deleted", if (record.deleted) 1 else 0)
            put("dirty", 0)
        }

        db.insert("entries", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)

        // Delete old splits and insert new ones
        db.execSQL("DELETE FROM entry_splits WHERE entry_id = ?", arrayOf(record.id))

        val splits = record.payload["splits"]?.jsonArray ?: return
        for (split in splits) {
            val splitObj = split.jsonObject
            val splitValues = ContentValues().apply {
                put("entry_id", record.id)
                put("member_id", splitObj["memberId"]?.jsonPrimitive?.content)
                put("share_cents", splitObj["shareCents"]?.jsonPrimitive?.long ?: 0)
                put("share_weight", splitObj["shareWeight"]?.jsonPrimitive?.int ?: 0)
            }
            db.insert("entry_splits", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, splitValues)
        }
    }

    // Finding 4: Add ledger_id scope (entries ids are UUIDs, but pattern applies for consistency)
    override fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        db.execSQL("""
            UPDATE entries
            SET dirty = 0
            WHERE ledger_id = ? AND id = ? AND local_rev = ?
        """.trimIndent(), arrayOf(ledgerId, id, rev))
    }
}
