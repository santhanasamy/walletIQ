package com.sparkwave.walletatease.core.data.database

import androidx.room.*

/**
 * Schema v12 entities with UUID ids, soft deletes, ledger scoping and trip support.
 * These replace the v11 auto-increment Long ids with TEXT UUID ids.
 */

@Entity(tableName = "ledgers")
internal data class LedgerRow(
    @PrimaryKey val id: String,                              // uid for personal, UUID for shared/trip
    val type: String,                                         // PERSONAL, SHARED, TRIP
    val name: String,
    @ColumnInfo(defaultValue = "'🏠'") val emoji: String,
    @ColumnInfo(defaultValue = "''") val color: String,
    @ColumnInfo(name = "owner_uid") val ownerUid: String,
    @ColumnInfo(defaultValue = "'USD'") val currency: String,
    @ColumnInfo(name = "default_category_id", defaultValue = "NULL") val defaultCategoryId: String?,
    @ColumnInfo(name = "start_date", defaultValue = "NULL") val startDate: String?,
    @ColumnInfo(name = "end_date", defaultValue = "NULL") val endDate: String?,
    @ColumnInfo(defaultValue = "0") val archived: Int,
    // Sync columns
    @ColumnInfo(name = "created_at", defaultValue = "0") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
    @ColumnInfo(name = "updated_by", defaultValue = "''") val updatedBy: String,
    @ColumnInfo(defaultValue = "0") val deleted: Int,
    @ColumnInfo(defaultValue = "1") val dirty: Int,
    @ColumnInfo(name = "local_rev", defaultValue = "0") val localRev: Int
)

@Entity(
    tableName = "ledger_members",
    primaryKeys = ["ledger_id", "id"]
)
internal data class MemberRow(
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    val id: String,                                           // UUID
    @ColumnInfo(defaultValue = "''") val uid: String,
    @ColumnInfo(name = "email_lower", defaultValue = "''") val emailLower: String,
    @ColumnInfo(name = "display_name", defaultValue = "''") val displayName: String,
    @ColumnInfo(defaultValue = "'EDITOR'") val role: String,  // OWNER, EDITOR, VIEWER
    @ColumnInfo(defaultValue = "'ACTIVE'") val status: String, // INVITED, ACTIVE, REMOVED
    // Sync columns
    @ColumnInfo(name = "created_at", defaultValue = "0") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
    @ColumnInfo(name = "updated_by", defaultValue = "''") val updatedBy: String,
    @ColumnInfo(defaultValue = "0") val deleted: Int,
    @ColumnInfo(defaultValue = "1") val dirty: Int,
    @ColumnInfo(name = "local_rev", defaultValue = "0") val localRev: Int
)

@Entity(
    tableName = "categories",
    primaryKeys = ["ledger_id", "id"],
    indices = [Index("ledger_id", "dirty")]
)
internal data class CategoryRow(
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    val id: String,                                           // b:<key> for built-ins, UUID for custom
    @ColumnInfo(name = "parent_id", defaultValue = "NULL") val parentId: String?,
    val name: String,
    @ColumnInfo(defaultValue = "'🏷️'") val icon: String,
    @ColumnInfo(defaultValue = "''") val color: String,
    @ColumnInfo(name = "sort_order", defaultValue = "0") val sortOrder: Int,
    @ColumnInfo(defaultValue = "0") val hidden: Int,
    @ColumnInfo(name = "builtin_key", defaultValue = "NULL") val builtinKey: String?,
    // Sync columns
    @ColumnInfo(name = "created_at", defaultValue = "0") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
    @ColumnInfo(name = "updated_by", defaultValue = "''") val updatedBy: String,
    @ColumnInfo(defaultValue = "0") val deleted: Int,
    @ColumnInfo(defaultValue = "1") val dirty: Int,
    @ColumnInfo(name = "local_rev", defaultValue = "0") val localRev: Int
)

@Entity(
    tableName = "entries",
    indices = [
        Index("ledger_id", "date"),
        Index("ledger_id", "dirty"),
        Index("category_id")
    ]
)
internal data class EntryRow(
    @PrimaryKey val id: String,                               // UUID
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    val cents: Long,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val note: String,
    val description: String,
    val date: String,
    val income: Int,
    @ColumnInfo(name = "recurring_id", defaultValue = "NULL") val recurringId: String?,
    @ColumnInfo(name = "occurrence_date", defaultValue = "NULL") val occurrenceDate: String?,
    @ColumnInfo(name = "paid_by_member_id", defaultValue = "NULL") val paidByMemberId: String?,
    @ColumnInfo(name = "split_mode", defaultValue = "'NONE'") val splitMode: String, // SplitMode name: NONE, EQUAL, EXACT, PERCENT, SHARES
    // Sync columns
    @ColumnInfo(name = "created_at", defaultValue = "0") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
    @ColumnInfo(name = "updated_by", defaultValue = "''") val updatedBy: String,
    @ColumnInfo(defaultValue = "0") val deleted: Int,
    @ColumnInfo(defaultValue = "1") val dirty: Int,
    @ColumnInfo(name = "local_rev", defaultValue = "0") val localRev: Int
)

@Entity(
    tableName = "entry_splits",
    primaryKeys = ["entry_id", "member_id"]
)
internal data class EntrySplitRow(
    @ColumnInfo(name = "entry_id") val entryId: String,
    @ColumnInfo(name = "member_id") val memberId: String,
    @ColumnInfo(name = "share_cents", defaultValue = "0") val shareCents: Long,
    @ColumnInfo(name = "share_weight", defaultValue = "0") val shareWeight: Int
)

@Entity(
    tableName = "recurring",
    indices = [Index("ledger_id", "dirty")]
)
internal data class RuleRow(
    @PrimaryKey val id: String,                               // UUID
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    val cents: Long,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val note: String,
    @ColumnInfo(name = "start_date") val start: String,
    val frequency: String,
    val active: Int,
    @ColumnInfo(name = "end_date") val endDate: String?,
    val income: Int,
    @ColumnInfo(name = "effective_on") val effectiveOn: String?,
    // Sync columns
    @ColumnInfo(name = "created_at", defaultValue = "0") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
    @ColumnInfo(name = "updated_by", defaultValue = "''") val updatedBy: String,
    @ColumnInfo(defaultValue = "0") val deleted: Int,
    @ColumnInfo(defaultValue = "1") val dirty: Int,
    @ColumnInfo(name = "local_rev", defaultValue = "0") val localRev: Int
)

@Entity(
    tableName = "budgets",
    primaryKeys = ["ledger_id", "category_id"]
)
internal data class BudgetRow(
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val cents: Long,
    // Sync columns
    @ColumnInfo(name = "created_at", defaultValue = "0") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
    @ColumnInfo(name = "updated_by", defaultValue = "''") val updatedBy: String,
    @ColumnInfo(defaultValue = "0") val deleted: Int,
    @ColumnInfo(defaultValue = "1") val dirty: Int,
    @ColumnInfo(name = "local_rev", defaultValue = "0") val localRev: Int
)

@Entity(
    tableName = "settlements",
    indices = [Index("ledger_id", "dirty")]
)
internal data class SettlementRow(
    @PrimaryKey val id: String,                               // UUID
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    @ColumnInfo(name = "from_member_id") val fromMemberId: String,
    @ColumnInfo(name = "to_member_id") val toMemberId: String,
    val cents: Long,
    val date: String,
    @ColumnInfo(defaultValue = "''") val note: String,
    // Sync columns
    @ColumnInfo(name = "created_at", defaultValue = "0") val createdAt: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
    @ColumnInfo(name = "updated_by", defaultValue = "''") val updatedBy: String,
    @ColumnInfo(defaultValue = "0") val deleted: Int,
    @ColumnInfo(defaultValue = "1") val dirty: Int,
    @ColumnInfo(name = "local_rev", defaultValue = "0") val localRev: Int
)

@Entity(
    tableName = "sync_state",
    primaryKeys = ["ledger_id", "collection"]
)
internal data class SyncStateRow(
    @ColumnInfo(name = "ledger_id") val ledgerId: String,
    val collection: String,
    @ColumnInfo(name = "cursor_ms", defaultValue = "0") val cursorMs: Long,
    @ColumnInfo(name = "last_success_at", defaultValue = "0") val lastSuccessAt: Long,
    @ColumnInfo(name = "last_error", defaultValue = "NULL") val lastError: String?
)
