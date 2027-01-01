package com.sparkwave.walletatease.core.data.repository

import android.util.Log
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.data.database.*
import com.sparkwave.walletatease.core.domain.repository.*
import com.sparkwave.walletatease.core.model.LedgerData
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.categoryKey
import com.sparkwave.walletatease.core.model.isCategoryNameValid
import com.sparkwave.walletatease.core.model.categoryGlyphs
import com.sparkwave.walletatease.core.model.recurringIncomeFrequencies
import com.sparkwave.walletatease.core.model.recurringExpenseFrequencies
import com.sparkwave.walletatease.core.model.effectiveBudgets
import com.sparkwave.walletatease.core.model.isBudgetable
import com.sparkwave.walletatease.core.model.allIconKeys
import java.time.LocalDate
import java.util.concurrent.Callable
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

internal suspend fun <T> attempt(errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter, block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    errorReporter.recordException(error, "RoomLedgerRepository")
    Result.failure(error)
}

internal class RoomLedgerRepository @Inject constructor(
    private val database: ExpenseDatabase,
    private val store: LedgerStore,
    private val activeLedgerStore: com.sparkwave.walletatease.core.data.ActiveLedgerStore,
    private val syncController: com.sparkwave.walletatease.core.sync.SyncController,
    private val errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter,
    private val io: CoroutineDispatcher
) : LedgerRepository {
    private val dao get() = database.ledger()

    private suspend fun <T> atomic(block: () -> T): Result<T> = attempt(errorReporter) {
        withContext(io) { database.runInTransaction(Callable { block() }) }
    }

    private fun categories(): List<String> {
        val hidden = store.hiddenCategories()
        val deleted = store.deletedCategoryKeys()
        return (categoryCatalog.builtIn.filterNot { it in hidden } +
            store.customCategories()).filterNot { categoryKey(it) in deleted }
    }

    // Phase 2: Added activeLedgerStore to react to ledger switches
    override val ledger = combine(
        database.invalidationTracker.createFlow("entries", "budgets", "recurring", "categories"),
        activeLedgerStore.activeLedgerId
    ) { _, _ -> Unit }.map {
        atomic {
            val cats = categories()
            val rawIcons = store.categoryIcons()
            val userOverrides = store.categoryIconOverrides()
            val resolvedIcons = rawIcons.mapValues { (_, icon) -> com.sparkwave.walletatease.core.model.resolveIconKey(icon) ?: icon }
            LedgerData(store.entries(), store.budgets(),
                store.rules(), store.occurrences(), cats, resolvedIcons, userOverrides,
                tripBudget = store.tripBudget())
        }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    // Phase 2: Multi-ledger support
    override val ledgers = database.invalidationTracker.createFlow(
        "ledgers", "ledger_members"
    ).map {
        atomic { store.allLedgers() }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    override val activeLedgerId: StateFlow<String> = activeLedgerStore.activeLedgerId

    override val activeLedgerReadOnly: Flow<Boolean> = combine(
        database.invalidationTracker.createFlow("ledgers", "ledger_members"),
        activeLedgerStore.activeLedgerId
    ) { _, _ -> Unit }.map {
        attempt(errorReporter) { withContext(io) { store.isActiveLedgerReadOnly() } }.getOrDefault(false)
    }.distinctUntilChanged()

    override suspend fun selectLedger(ledgerId: String) = attempt(errorReporter) {
        activeLedgerStore.selectLedger(ledgerId)
    }

    override suspend fun save(entry: Entry, acceptDuplicate: Boolean) = atomic<SaveResult> {
        require(entry.cents > 0 && entry.category.isNotBlank())
        LocalDate.parse(entry.date)
        val id = entry.id.takeUnless { it.isBlank() }
        if (!acceptDuplicate && store.hasDuplicate(entry.date, entry.cents, id)) {
            return@atomic SaveResult.PossibleDuplicate
        }
        if (id == null) {
            val newId = store.add(entry.cents, entry.category, entry.note, entry.date, entry.income, entry.description)
            syncController.scheduleExpeditedSync()
            SaveResult.Saved(newId)
        } else {
            store.update(id, entry.cents, entry.category, entry.note, entry.date, entry.income, entry.description)
            syncController.scheduleExpeditedSync()
            SaveResult.Saved(id)
        }
    }

    override suspend fun delete(id: String) = atomic {
        store.delete(id)
        syncController.scheduleExpeditedSync()
    }

    override suspend fun budget(category: String, cents: Long) = atomic {
        require(category.isNotBlank() && cents >= 0)
        require(category == com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET || category in categories()) { "Category not found" }
        store.setBudget(category, cents)
        syncController.scheduleExpeditedSync()
    }

    override suspend fun removeBudget(category: String) = atomic {
        require(category.isNotBlank())
        store.removeBudget(category)
        syncController.scheduleExpeditedSync()
    }

    override suspend fun postDue(today: LocalDate) = atomic { store.generateDue(today) }

    override suspend fun saveRule(rule: RecurringRule, updatePosted: Boolean) = atomic {
        with(rule) {
            require(cents > 0 && category.isNotBlank())
            require(frequency in (if (income) recurringIncomeFrequencies else recurringExpenseFrequencies))
            val first = LocalDate.parse(start)
            endDate?.let { require(!LocalDate.parse(it).isBefore(first)) }
            if (id.isBlank()) store.addRule(cents, category, note, start, frequency, endDate, income)
            else {
                val old = store.rules().single { it.id == id }
                require(old.income == income)
                store.updateRule(old, cents, category, note, start, frequency, endDate)
                // Fix #2: Option to update posted entries
                if (updatePosted) {
                    store.updatePostedEntries(old, cents, category, note)
                }
            }
        }
        store.generateDue()
        syncController.scheduleExpeditedSync()
    }

    override suspend fun activate(id: String, active: Boolean) = atomic {
        store.toggleRule(id, active)
        if (active) store.generateDue()
        syncController.scheduleExpeditedSync()
    }

    override suspend fun deleteRule(id: String, deletePosted: Boolean) = atomic {
        store.deleteRule(id, deletePosted)
        syncController.scheduleExpeditedSync()
    }

    override suspend fun postedCount(ruleId: String) = atomic { store.postedCount(ruleId) }

    override suspend fun saveCategory(original: String?, name: String, icon: String) = atomic {
        val names = categories()
        require(isCategoryNameValid(name) && name == name.trim() && icon in categoryGlyphs)
        require(names.none { it != original && categoryKey(it) == categoryKey(name) })
        if (original == null) {
            check(store.createCategory(name, icon))
        } else {
            require(original in names)
            check(store.renameCategory(original, name, icon, names, store.categoryIcons()))
        }
        if (" › " in name) {
            val parent = name.substringBefore(" › ")
            require(parent in names)
            val hadNoChildren = names.none { it != original && it.startsWith("$parent › ") }
            // Create "Other" child when adding the first non-Other child
            // Parent budgets stay on the parent now (no longer moved to Other)
            if (hadNoChildren && name != com.sparkwave.walletatease.core.model.otherChildOf(parent)) {
                store.ensureOtherChild(parent)
            }
        }
        syncController.scheduleExpeditedSync()
    }

    override suspend fun deleteCategory(name: String, replacement: String?) = atomic {
        val names = categories()
        require(name in names)
        require(replacement == null || com.sparkwave.walletatease.core.model.isBudgetable(replacement, names))
        store.deleteCategory(name, names, replacement)
        syncController.scheduleExpeditedSync()
    }

    override suspend fun setCategoryIcon(name: String, iconKey: String) = atomic {
        val names = categories() + categoryCatalog.incomeTypes
        require(name in names) { "Category not found" }
        require(iconKey in allIconKeys) { "Invalid icon key" }
        check(store.setCategoryIcon(name, iconKey))
        syncController.scheduleExpeditedSync()
    }

    override suspend fun resetCategoryIcon(name: String) = atomic {
        val names = categories() + categoryCatalog.incomeTypes
        require(name in names) { "Category not found" }
        check(store.resetCategoryIcon(name))
        syncController.scheduleExpeditedSync()
    }

    override suspend fun backup() = atomic { store.backup() }
    override suspend fun restore(json: String) = atomic { store.restore(json) }

    override suspend fun counts() = atomic { store.counts() }
    override suspend fun isEmpty() = atomic { store.isEmpty() }
    override suspend fun eraseAll() = atomic { store.clearAll() }

    // Phase 2: Debug only
    override suspend fun createDebugLedger(name: String, emoji: String) = atomic {
        store.createLocalSharedLedger(name, emoji)
    }

    // Plan 3: Trip management
    override suspend fun getEntrySplits(entryId: String) = atomic<com.sparkwave.walletatease.core.model.trip.EntryWithSplits?> {
        store.getEntrySplits(entryId)
    }

    override suspend fun saveTripEntry(
        entry: Entry,
        paidByMemberId: String,
        splits: List<com.sparkwave.walletatease.core.model.trip.Split>,
        acceptDuplicate: Boolean
    ) = atomic<SaveResult> {
        require(entry.cents > 0 && entry.category.isNotBlank())
        require(paidByMemberId.isNotBlank())
        require(splits.isNotEmpty())
        require(splits.sumOf { it.shareCents } == entry.cents) { "Splits must sum to entry amount" }

        LocalDate.parse(entry.date)

        val id = entry.id.takeUnless { it.isBlank() }
        if (!acceptDuplicate && store.hasDuplicate(entry.date, entry.cents, id)) {
            return@atomic SaveResult.PossibleDuplicate
        }

        val splitMode = when {
            splits.all { it.shareWeight == 0 } && splits.map { it.shareCents }.distinct().size == 1 -> "EQUAL"
            splits.any { it.shareWeight > 0 } && splits.sumOf { it.shareWeight.toLong() } == 100L -> "PERCENT"
            splits.any { it.shareWeight > 0 } -> "SHARES"
            else -> "EXACT"
        }

        if (id == null) {
            val newId = store.addTripEntry(
                entry.cents,
                entry.category,
                entry.note,
                entry.date,
                entry.income,
                entry.description,
                paidByMemberId,
                splitMode,
                splits
            )
            syncController.scheduleExpeditedSync()
            SaveResult.Saved(newId)
        } else {
            store.updateTripEntry(
                id,
                entry.cents,
                entry.category,
                entry.note,
                entry.date,
                entry.income,
                entry.description,
                paidByMemberId,
                splitMode,
                splits
            )
            syncController.scheduleExpeditedSync()
            SaveResult.Saved(id)
        }
    }

    override val tripMembers = combine(
        database.invalidationTracker.createFlow("ledger_members"),
        activeLedgerStore.activeLedgerId
    ) { _, _ -> Unit }.map {
        atomic { store.tripMembers() }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    override val tripBalances = combine(
        database.invalidationTracker.createFlow("entries", "entry_splits", "settlements", "ledger_members"),
        activeLedgerStore.activeLedgerId
    ) { _, _ -> Unit }.map {
        atomic {
            val members = store.tripMembers()
            val memberIds = members.map { it.id }
            val entriesWithSplits = store.entriesWithSplits()
            val settlements = store.settlements()

            val (netBalances, transfers) = com.sparkwave.walletatease.core.model.trip.Balances.calculate(
                memberIds,
                entriesWithSplits,
                settlements
            )

            TripBalances(netBalances, transfers)
        }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    override val tripEntrySplits = combine(
        database.invalidationTracker.createFlow("entries", "entry_splits"),
        activeLedgerStore.activeLedgerId
    ) { _, _ -> Unit }.map {
        atomic { store.entriesWithSplits().associate { (entry, splits) -> entry.id to splits } }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    override val tripSummary = combine(
        database.invalidationTracker.createFlow("entries", "entry_splits", "ledger_members"),
        activeLedgerStore.activeLedgerId
    ) { _, _ -> Unit }.map {
        atomic {
            val paidByMember = store.tripPaidByPersonExpenseOnly()
            val shareByMember = store.tripSpentByPersonExpenseOnly()
            val totalSpent = paidByMember.values.sum()
            TripSummary(totalSpent, paidByMember, shareByMember)
        }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    override val tripSettlements = combine(
        database.invalidationTracker.createFlow("settlements"),
        activeLedgerStore.activeLedgerId
    ) { _, _ -> Unit }.map {
        atomic { store.settlements() }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    override suspend fun saveSettlement(settlement: com.sparkwave.walletatease.core.model.trip.Settlement) = atomic {
        require(settlement.cents > 0)
        require(settlement.fromMemberId.isNotBlank())
        require(settlement.toMemberId.isNotBlank())
        require(settlement.fromMemberId != settlement.toMemberId)
        LocalDate.parse(settlement.date)

        store.saveSettlement(settlement)
        syncController.scheduleExpeditedSync()
    }

    override suspend fun deleteSettlement(id: String) = atomic {
        store.deleteSettlement(id)
        syncController.scheduleExpeditedSync()
    }

    override suspend fun tripSpentByPerson(): Result<Map<String, Long>> = atomic {
        store.tripSpentByPerson()
    }

    override suspend fun tripPaidByPerson(): Result<Map<String, Long>> = atomic {
        store.tripPaidByPerson()
    }

    // Reset Data support
    override suspend fun countSoftReset(
        ledgerId: String,
        scope: com.sparkwave.walletatease.core.datareset.PersonScope,
        memberIds: Set<String>,
        uids: Set<String>
    ): Result<com.sparkwave.walletatease.core.datareset.ResetCount> = atomic {
        val ledger = store.getLedgerInfo(ledgerId)
        val (entries, settlements) = store.countSoftReset(ledgerId, scope, memberIds, uids)
        com.sparkwave.walletatease.core.datareset.ResetCount(
            ledgerName = ledger.name,
            people = emptyList(), // Filled by service
            entries = entries,
            settlements = settlements
        )
    }

    override suspend fun tombstoneTransactions(
        ledgerId: String,
        scope: com.sparkwave.walletatease.core.datareset.PersonScope,
        memberIds: Set<String>,
        uids: Set<String>
    ): Result<com.sparkwave.walletatease.core.datareset.ResetCount> = atomic {
        val ledger = store.getLedgerInfo(ledgerId)
        val (entries, settlements) = store.tombstoneTransactions(ledgerId, scope, memberIds, uids)
        com.sparkwave.walletatease.core.datareset.ResetCount(
            ledgerName = ledger.name,
            people = emptyList(),
            entries = entries,
            settlements = settlements
        )
    }

    override suspend fun emptyLedger(ledgerId: String): Result<com.sparkwave.walletatease.core.datareset.ResetCount> = atomic {
        val ledger = store.getLedgerInfo(ledgerId)
        val (entries, settlements) = store.emptyLedger(ledgerId)
        com.sparkwave.walletatease.core.datareset.ResetCount(
            ledgerName = ledger.name,
            people = emptyList(),
            entries = entries,
            settlements = settlements,
            action = com.sparkwave.walletatease.core.datareset.HardAction.EMPTY
        )
    }

    override suspend fun hasUnsyncedChanges(ledgerId: String): Result<Boolean> = atomic {
        store.hasUnsyncedChanges(ledgerId)
    }
}
