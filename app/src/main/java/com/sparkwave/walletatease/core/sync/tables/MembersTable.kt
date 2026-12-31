package com.sparkwave.walletatease.core.sync.tables

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.SyncTable
import kotlinx.serialization.json.*
import java.time.Instant

/**
 * SyncTable for the ledger_members table.
 */
internal object MembersTable : SyncTable {
    override val collection = "members"

    override fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>> {
        val result = mutableListOf<Pair<SyncRecord, Long>>()
        db.query("""
            SELECT ledger_id, id, uid, email_lower, display_name, role, status,
                   created_at, updated_at, updated_by, deleted, local_rev
            FROM ledger_members
            WHERE ledger_id = ? AND dirty = 1
        """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
            while (cursor.moveToNext()) {
                val memberId = cursor.getString(1)
                val payload = buildJsonObject {
                    put("uid", cursor.getString(2))
                    put("emailLower", cursor.getString(3))
                    put("displayName", cursor.getString(4))
                    put("role", cursor.getString(5))
                    put("status", cursor.getString(6))
                    put("createdAt", cursor.getLong(7))
                }
                val record = SyncRecord(
                    collection = collection,
                    ledgerId = ledgerId,
                    id = memberId,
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
            FROM ledger_members
            WHERE ledger_id = ? AND id = ?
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
            put("id", record.id)
            put("uid", record.payload["uid"]?.jsonPrimitive?.content ?: "")
            put("email_lower", record.payload["emailLower"]?.jsonPrimitive?.content ?: "")
            put("display_name", record.payload["displayName"]?.jsonPrimitive?.content ?: "")
            put("role", record.payload["role"]?.jsonPrimitive?.content ?: "EDITOR")
            put("status", record.payload["status"]?.jsonPrimitive?.content ?: "ACTIVE")
            put("created_at", record.payload["createdAt"]?.jsonPrimitive?.long ?: Instant.now().toEpochMilli())
            put("updated_at", record.updatedAt)
            put("updated_by", record.updatedBy)
            put("deleted", if (record.deleted) 1 else 0)
            put("dirty", 0)
        }

        db.insert("ledger_members", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    // Finding 4: Scope by ledger_id for consistency (member ids are UUIDs, but pattern applies)
    override fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        db.execSQL("""
            UPDATE ledger_members
            SET dirty = 0
            WHERE ledger_id = ? AND id = ? AND local_rev = ?
        """.trimIndent(), arrayOf(ledgerId, id, rev))
    }
}
