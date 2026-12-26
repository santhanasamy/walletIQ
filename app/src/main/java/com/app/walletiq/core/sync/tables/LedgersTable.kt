package com.app.walletiq.core.sync.tables

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.app.walletiq.core.sync.SyncRecord
import com.app.walletiq.core.sync.SyncTable
import kotlinx.serialization.json.*
import java.time.Instant

/**
 * SyncTable for the ledgers table.
 */
internal object LedgersTable : SyncTable {
    override val collection = "ledgers"

    override fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>> {
        val result = mutableListOf<Pair<SyncRecord, Long>>()
        db.query("""
            SELECT id, type, name, emoji, color, owner_uid, currency, default_category_id,
                   start_date, end_date, archived, created_at, updated_at, updated_by,
                   deleted, local_rev
            FROM ledgers
            WHERE id = ? AND dirty = 1
        """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val ownerUid = cursor.getString(5)
                val updatedBy = cursor.getString(13)

                // Finding 1: Only push ledger record if current user is the owner
                // Invitees seed with dirty=0, but if dirty=1, skip unless owner
                // A blank updated_by (seeded or adopted personal ledger) is the owner's own row.
                if (!updatedBy.isNullOrBlank() && !ownerUid.isNullOrBlank() && updatedBy != ownerUid) {
                    // Not the owner; mark clean without pushing
                    db.execSQL("""
                        UPDATE ledgers
                        SET dirty = 0
                        WHERE id = ? AND local_rev = ?
                    """.trimIndent(), arrayOf(id, cursor.getLong(15)))
                    continue
                }

                val payload = buildJsonObject {
                    put("type", cursor.getString(1))
                    put("name", cursor.getString(2))
                    put("emoji", cursor.getString(3))
                    put("color", cursor.getString(4))
                    put("ownerUid", ownerUid)
                    put("currency", cursor.getString(6))
                    cursor.getString(7)?.let { put("defaultCategoryId", it) }
                    cursor.getString(8)?.let { put("startDate", it) }
                    cursor.getString(9)?.let { put("endDate", it) }
                    put("archived", cursor.getInt(10) == 1)
                    put("createdAt", cursor.getLong(11))
                }
                val record = SyncRecord(
                    collection = collection,
                    ledgerId = id,
                    id = id,
                    updatedAt = cursor.getLong(12),
                    updatedBy = updatedBy,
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
            FROM ledgers
            WHERE id = ?
        """.trimIndent(), arrayOf(record.id)).use { cursor ->
            if (cursor.moveToFirst()) {
                val localUpdatedAt = cursor.getLong(0)
                val localUpdatedBy = cursor.getString(1)
                val localDirty = cursor.getInt(2) == 1

                // Incoming wins unless local is dirty and (local.updated_at > remote.updatedAt
                // OR they're equal and local.updatedBy > remote.updatedBy)
                if (localDirty) {
                    if (localUpdatedAt > record.updatedAt) return
                    if (localUpdatedAt == record.updatedAt && localUpdatedBy > record.updatedBy) return
                }
            }
        }

        // Apply the record
        val values = ContentValues().apply {
            put("id", record.id)
            put("type", record.payload["type"]?.jsonPrimitive?.content)
            put("name", record.payload["name"]?.jsonPrimitive?.content)
            put("emoji", record.payload["emoji"]?.jsonPrimitive?.content)
            put("color", record.payload["color"]?.jsonPrimitive?.content ?: "")
            put("owner_uid", record.payload["ownerUid"]?.jsonPrimitive?.content)
            put("currency", record.payload["currency"]?.jsonPrimitive?.content ?: "USD")
            put("default_category_id", record.payload["defaultCategoryId"]?.jsonPrimitive?.contentOrNull)
            put("start_date", record.payload["startDate"]?.jsonPrimitive?.contentOrNull)
            put("end_date", record.payload["endDate"]?.jsonPrimitive?.contentOrNull)
            put("archived", if (record.payload["archived"]?.jsonPrimitive?.boolean == true) 1 else 0)
            put("created_at", record.payload["createdAt"]?.jsonPrimitive?.long ?: Instant.now().toEpochMilli())
            put("updated_at", record.updatedAt)
            put("updated_by", record.updatedBy)
            put("deleted", if (record.deleted) 1 else 0)
            put("dirty", 0)  // incoming record is clean
        }

        db.insert("ledgers", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    // Finding 4: Ledgers table doesn't need ledger_id scope (id=ledgerId), but update signature
    override fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        db.execSQL("""
            UPDATE ledgers
            SET dirty = 0
            WHERE id = ? AND local_rev = ?
        """.trimIndent(), arrayOf(id, rev))
    }
}
