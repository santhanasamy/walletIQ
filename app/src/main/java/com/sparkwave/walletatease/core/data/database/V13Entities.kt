package com.sparkwave.walletatease.core.data.database

import androidx.room.*

/**
 * Schema v13 entities: adds sync_quarantine table for dead-letter rejected writes.
 */

@Entity(
    tableName = "sync_quarantine",
    primaryKeys = ["ledger_id", "collection", "row_id"],
    indices = [Index(value = ["ledger_id"])]
)
internal data class SyncQuarantineRow(
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    val collection: String,
    @ColumnInfo(name = "row_id") val rowId: String,
    @ColumnInfo(name = "local_rev") val localRev: Long,
    val reason: String,
    val detail: String?,
    @ColumnInfo(name = "rejected_at") val rejectedAt: Long
)
