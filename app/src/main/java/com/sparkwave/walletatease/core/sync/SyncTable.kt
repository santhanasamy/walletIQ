package com.sparkwave.walletatease.core.sync

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Maps one Room table to/from SyncRecords.
 * One implementation per synced table (entries, categories, recurring, budgets, ledgers, members, settlements).
 */
internal interface SyncTable {
    /** Collection name in the backend (e.g. "entries", "categories") */
    val collection: String

    /**
     * Read all dirty rows for the given ledger.
     * @return List of (SyncRecord, local_rev) pairs. The local_rev is used to detect concurrent edits.
     */
    fun dirty(db: SupportSQLiteDatabase, ledgerId: String): List<Pair<SyncRecord, Long>>

    /**
     * Apply an incoming record from the backend.
     * Implements last-writer-wins conflict resolution:
     * - Incoming wins unless local row is dirty AND local.updated_at > remote.updatedAt
     * - Ties break by larger updatedBy (string comparison)
     */
    fun apply(db: SupportSQLiteDatabase, record: SyncRecord)

    /**
     * Mark a row clean after successful push.
     * Only clears dirty=0 if local_rev matches (edit during push keeps it dirty).
     * Finding 4: Added ledgerId parameter to scope WHERE clause for tables with repeated ids across ledgers.
     */
    fun markClean(db: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long)
}
