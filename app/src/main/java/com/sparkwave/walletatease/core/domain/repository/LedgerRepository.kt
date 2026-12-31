package com.sparkwave.walletatease.core.domain.repository

import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.model.*
import com.sparkwave.walletatease.core.model.trip.*
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

internal sealed interface SaveResult {
    data class Saved(val id: String) : SaveResult
    data object PossibleDuplicate : SaveResult
}

internal interface LedgerRepository {
    // Phase 2: Multi-ledger support
    val ledgers: Flow<Result<List<LedgerInfo>>>
    val activeLedgerId: StateFlow<String>
    suspend fun selectLedger(ledgerId: String): Result<Unit>
    /**
     * True while the active ledger is read-only for this user (a VIEWER member of a shared or trip
     * ledger). Re-emits when the active ledger or the member rows change. Defaults to never read-only.
     */
    val activeLedgerReadOnly: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)

    // Active ledger operations (all scoped to the active ledger)
    val ledger: Flow<Result<LedgerData>>
    suspend fun save(entry: Entry, acceptDuplicate: Boolean = false): Result<SaveResult>
    suspend fun delete(id: String): Result<Unit>
    suspend fun budget(category: String, cents: Long): Result<Unit>
    suspend fun removeBudget(category: String): Result<Unit>
    suspend fun postDue(today: LocalDate): Result<Unit>
    suspend fun saveRule(rule: RecurringRule, updatePosted: Boolean = false): Result<Unit>
    suspend fun activate(id: String, active: Boolean): Result<Unit>
    suspend fun deleteRule(id: String, deletePosted: Boolean = false): Result<Unit>
    suspend fun postedCount(ruleId: String): Result<Int>
    suspend fun saveCategory(original: String?, name: String, icon: String): Result<Unit>
    suspend fun deleteCategory(name: String, replacement: String?): Result<Unit>
    suspend fun setCategoryIcon(name: String, iconKey: String): Result<Unit>
    suspend fun resetCategoryIcon(name: String): Result<Unit>
    suspend fun backup(): Result<String>
    suspend fun restore(json: String): Result<Unit>
    suspend fun counts(): Result<BackupCounts>
    /** True when no ledger table has a row, including hidden categories and icon overrides. */
    suspend fun isEmpty(): Result<Boolean>
    suspend fun eraseAll(): Result<Unit>

    // Phase 2: Debug only
    suspend fun createDebugLedger(name: String, emoji: String): Result<String>

    // Plan 3: Trip management (active ledger must be TRIP type)
    /**
     * Save a trip entry with payer and splits.
     * Writes entry and splits atomically.
     */
    suspend fun saveTripEntry(
        entry: Entry,
        paidByMemberId: String,
        splits: List<Split>,
        acceptDuplicate: Boolean = false
    ): Result<SaveResult>

    /**
     * Get entry splits for editing.
     * Returns null if entry doesn't exist or is not a trip entry.
     */
    suspend fun getEntrySplits(entryId: String): Result<EntryWithSplits?>

    /**
     * Flow of trip members for the active trip ledger.
     * Returns all members regardless of status (INVITED, ACTIVE, LEFT).
     */
    val tripMembers: Flow<Result<List<Member>>>

    /**
     * Flow of balances for the active trip ledger.
     * Returns net balance per member and suggested transfers.
     */
    val tripBalances: Flow<Result<TripBalances>>

    /** Payer, split mode and shares of every trip entry in the active ledger, keyed by entry id. */
    val tripEntrySplits: Flow<Result<Map<String, com.sparkwave.walletatease.core.model.trip.EntryWithSplits>>>
        get() = kotlinx.coroutines.flow.flowOf(Result.success(emptyMap()))

    /**
     * Trip summary: total spent and per-member paid/share totals for the active trip ledger.
     * Reactive Flow that updates when entries, splits, or members change.
     */
    val tripSummary: Flow<Result<TripSummary>>
        get() = kotlinx.coroutines.flow.flowOf(Result.success(TripSummary()))

    /**
     * Record a settlement payment between two members.
     */
    suspend fun saveSettlement(settlement: Settlement): Result<Unit>

    /**
     * Delete a settlement (soft delete).
     */
    suspend fun deleteSettlement(id: String): Result<Unit>

    /**
     * Flow of all settlements for the active trip ledger (excluding soft-deleted).
     */
    val tripSettlements: Flow<Result<List<Settlement>>>

    /**
     * Get spending per person (sum of split shares).
     * Returns map of memberId to total cents spent (their share).
     */
    suspend fun tripSpentByPerson(): Result<Map<String, Long>>

    /**
     * Get payments per person (sum of entries they paid for).
     * Returns map of memberId to total cents paid.
     */
    suspend fun tripPaidByPerson(): Result<Map<String, Long>>

    // Reset Data support
    /**
     * Count entries and settlements for a soft reset preview (ledger-scoped).
     * @param scope EVERYONE, ONLY_ME, or SELECTED
     * @param memberIds Trip: member ids. Shared: empty.
     * @param uids Shared: uids. Trip: empty.
     */
    suspend fun countSoftReset(
        ledgerId: String,
        scope: com.sparkwave.walletatease.core.datareset.PersonScope,
        memberIds: Set<String>,
        uids: Set<String>
    ): Result<com.sparkwave.walletatease.core.datareset.ResetCount>

    /**
     * Tombstone entries and settlements for a soft reset (ledger-scoped).
     * Returns the actual counts tombstoned.
     */
    suspend fun tombstoneTransactions(
        ledgerId: String,
        scope: com.sparkwave.walletatease.core.datareset.PersonScope,
        memberIds: Set<String>,
        uids: Set<String>
    ): Result<com.sparkwave.walletatease.core.datareset.ResetCount>

    /**
     * Empty a ledger (ledger-scoped).
     * Personal: tombstone entries, settlements, budgets, recurring, custom categories, restore built-ins.
     * Returns count of entries and settlements tombstoned.
     */
    suspend fun emptyLedger(ledgerId: String): Result<com.sparkwave.walletatease.core.datareset.ResetCount>

    /**
     * Check if a ledger has unsynced changes (ledger-scoped).
     */
    suspend fun hasUnsyncedChanges(ledgerId: String): Result<Boolean>
}

/**
 * Trip summary for the details screen.
 * All amounts in cents; map keys are ledger_members ids.
 */
internal data class TripSummary(
    val totalSpent: Long = 0,
    val paidByMember: Map<String, Long> = emptyMap(),
    val shareByMember: Map<String, Long> = emptyMap()
)

/**
 * Trip balances aggregate.
 */
internal data class TripBalances(
    val netBalances: Map<String, Long>,
    val suggestedTransfers: List<Transfer>
)

internal interface ChartPreferences {
    fun observe(key: String): Flow<Result<String?>>
    suspend fun select(key: String, mode: String): Result<Unit>
}
