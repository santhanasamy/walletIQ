package com.sparkwave.walletatease.core.sync.tables

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.SyncTable
import kotlinx.serialization.json.*
import java.time.Instant

/**
 * SyncTable for the categories table.
 * Handles category name collision merging during apply (keep smaller id, re-point rows, tombstone larger).
 */
internal object CategoriesTable : SyncTable {
    override val collection = "categories"

    override fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>> {
        val result = mutableListOf<Pair<SyncRecord, Long>>()
        db.query("""
            SELECT ledger_id, id, parent_id, name, icon, color, sort_order, hidden, builtin_key,
                   created_at, updated_at, updated_by, deleted, local_rev
            FROM categories
            WHERE ledger_id = ? AND dirty = 1
        """.trimIndent(), arrayOf(ledgerId)).use { cursor ->
            while (cursor.moveToNext()) {
                val categoryId = cursor.getString(1)
                val payload = buildJsonObject {
                    cursor.getString(2)?.let { put("parentId", it) }
                    put("name", cursor.getString(3))
                    put("icon", cursor.getString(4))
                    put("color", cursor.getString(5))
                    put("sortOrder", cursor.getInt(6))
                    put("hidden", cursor.getInt(7) == 1)
                    cursor.getString(8)?.let { put("builtinKey", it) }
                    put("createdAt", cursor.getLong(9))
                }
                val record = SyncRecord(
                    collection = collection,
                    ledgerId = ledgerId,
                    id = categoryId,
                    updatedAt = cursor.getLong(10),
                    updatedBy = cursor.getString(11),
                    deleted = cursor.getInt(12) == 1,
                    payload = payload
                )
                val localRev = cursor.getLong(13)
                result.add(record to localRev)
            }
        }
        return result
    }

    override fun apply(db: SupportSQLiteDatabase, record: SyncRecord) {
        // Check for category name collision (same parent_id and name, case-insensitive)
        val incomingParentId = record.payload["parentId"]?.jsonPrimitive?.contentOrNull
        val incomingName = record.payload["name"]?.jsonPrimitive?.content ?: return

        // Finding 9: Fix null parent collision check - handle NULL correctly
        var collidingId: String? = null
        if (incomingParentId == null) {
            // Null parent: match rows where parent_id IS NULL
            db.query("""
                SELECT id
                FROM categories
                WHERE ledger_id = ?
                  AND parent_id IS NULL
                  AND LOWER(name) = LOWER(?)
                  AND deleted = 0
                  AND id != ?
            """.trimIndent(), arrayOf(
                record.ledgerId,
                incomingName,
                record.id
            )).use { cursor ->
                if (cursor.moveToFirst()) {
                    collidingId = cursor.getString(0)
                }
            }
        } else {
            // Non-null parent: match rows where parent_id = incomingParentId
            db.query("""
                SELECT id
                FROM categories
                WHERE ledger_id = ?
                  AND parent_id = ?
                  AND LOWER(name) = LOWER(?)
                  AND deleted = 0
                  AND id != ?
            """.trimIndent(), arrayOf(
                record.ledgerId,
                incomingParentId,
                incomingName,
                record.id
            )).use { cursor ->
                if (cursor.moveToFirst()) {
                    collidingId = cursor.getString(0)
                }
            }
        }

        // If collision exists, keep the one with smaller id, tombstone the other
        // Finding 5: Prefer built-in ids (b:*) over UUIDs, scope re-pointing by ledger_id
        collidingId?.let { existingId ->
            val keepId: String
            val tombstoneId: String
            // Prefer built-in category ids (b:*) over UUIDs
            val recordIsBuiltin = record.id.startsWith("b:")
            val existingIsBuiltin = existingId.startsWith("b:")
            if (recordIsBuiltin && !existingIsBuiltin) {
                keepId = record.id
                tombstoneId = existingId
            } else if (existingIsBuiltin && !recordIsBuiltin) {
                keepId = existingId
                tombstoneId = record.id
            } else {
                // Both built-in or both custom: prefer smaller id
                if (record.id < existingId) {
                    keepId = record.id
                    tombstoneId = existingId
                } else {
                    keepId = existingId
                    tombstoneId = record.id
                }
            }

            // Finding 5: Re-point entries, recurring, budgets to the kept category before tombstoning
            // Scope by ledger_id since category_ids repeat across ledgers
            db.execSQL("UPDATE entries SET category_id = ?, dirty = 1, local_rev = local_rev + 1 WHERE ledger_id = ? AND category_id = ?",
                arrayOf(keepId, record.ledgerId, tombstoneId))
            db.execSQL("UPDATE recurring SET category_id = ?, dirty = 1, local_rev = local_rev + 1 WHERE ledger_id = ? AND category_id = ?",
                arrayOf(keepId, record.ledgerId, tombstoneId))
            db.execSQL("UPDATE budgets SET category_id = ?, dirty = 1, local_rev = local_rev + 1 WHERE ledger_id = ? AND category_id = ?",
                arrayOf(keepId, record.ledgerId, tombstoneId))

            // Tombstone the loser (mark deleted and dirty so it syncs)
            db.execSQL("""
                UPDATE categories
                SET deleted = 1, updated_at = ?, dirty = 1, local_rev = local_rev + 1
                WHERE ledger_id = ? AND id = ?
            """.trimIndent(), arrayOf(Instant.now().toEpochMilli(), record.ledgerId, tombstoneId))

            // If incoming record should be tombstoned, we're done
            if (tombstoneId == record.id) return
        }

        // Check if local row exists and apply LWW rule
        db.query("""
            SELECT updated_at, updated_by, dirty
            FROM categories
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
            put("parent_id", record.payload["parentId"]?.jsonPrimitive?.contentOrNull)
            put("name", incomingName)
            put("icon", record.payload["icon"]?.jsonPrimitive?.content ?: "🏷️")
            put("color", record.payload["color"]?.jsonPrimitive?.content ?: "")
            put("sort_order", record.payload["sortOrder"]?.jsonPrimitive?.int ?: 0)
            put("hidden", if (record.payload["hidden"]?.jsonPrimitive?.boolean == true) 1 else 0)
            put("builtin_key", record.payload["builtinKey"]?.jsonPrimitive?.contentOrNull)
            put("created_at", record.payload["createdAt"]?.jsonPrimitive?.long ?: Instant.now().toEpochMilli())
            put("updated_at", record.updatedAt)
            put("updated_by", record.updatedBy)
            put("deleted", if (record.deleted) 1 else 0)
            put("dirty", 0)
        }

        db.insert("categories", android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    // Finding 4: markClean must scope by ledger_id - builtin ids repeat across ledgers
    override fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        db.execSQL("""
            UPDATE categories
            SET dirty = 0
            WHERE ledger_id = ? AND id = ? AND local_rev = ?
        """.trimIndent(), arrayOf(ledgerId, id, rev))
    }
}
