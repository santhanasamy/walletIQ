package com.app.walletiq.core.data.repository

import com.app.walletiq.*
import com.app.walletiq.core.data.database.*
import com.app.walletiq.core.domain.repository.*
import com.app.walletiq.core.model.Ledger
import com.app.walletiq.core.data.database.BudgetRow
import com.app.walletiq.core.data.database.EntryRow
import com.app.walletiq.core.data.database.ExpenseDatabase
import com.app.walletiq.core.model.defaultCategories
import com.app.walletiq.core.model.categoryCatalog
import com.app.walletiq.core.model.categoryKey
import com.app.walletiq.core.model.isCategoryNameValid
import com.app.walletiq.core.model.categoryGlyphs
import com.app.walletiq.core.model.recurringIncomeFrequencies
import com.app.walletiq.core.model.recurringExpenseFrequencies
import com.app.walletiq.core.model.effectiveBudgets
import com.app.walletiq.core.model.isBudgetable
import com.app.walletiq.core.model.allIconKeys
import java.time.LocalDate
import java.util.concurrent.Callable
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

internal suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Result.failure(error)
}

internal class RoomLedgerRepository @Inject constructor(
    private val database: ExpenseDatabase,
    private val store: LedgerStore,
    private val io: CoroutineDispatcher
) : LedgerRepository {
    private val dao get() = database.ledger()

    private suspend fun <T> atomic(block: () -> T): Result<T> = attempt {
        withContext(io) { database.runInTransaction(Callable { block() }) }
    }

    private fun categories(): List<String> {
        val hidden = dao.hidden().toSet()
        val deleted = dao.deleted().toSet()
        return (categoryCatalog.builtIn.filterNot { it in hidden } +
            dao.categories().map { it.name }).filterNot { categoryKey(it) in deleted }
    }

    override val ledger = database.invalidationTracker.createFlow(
        "entries", "budgets", "recurring", "recurring_occurrences",
        "custom_categories", "hidden_categories", "deleted_categories", "category_icons"
    ).map {
        atomic {
            val cats = categories()
            val rawIcons = store.categoryIcons()
            val userOverrides = store.categoryIconOverrides()
            val resolvedIcons = rawIcons.mapValues { (_, icon) -> com.app.walletiq.core.model.resolveIconKey(icon) ?: icon }
            // Parent budgets are now allowed, so no need to filter with effectiveBudgets
            Ledger(dao.entries(), dao.budgets().associate { it.category to it.cents },
                dao.rules(), dao.occurrences(), cats, resolvedIcons, userOverrides)
        }
    }.distinctUntilChanged().catch { emit(Result.failure(it)) }

    override suspend fun save(entry: Entry, acceptDuplicate: Boolean) = atomic<SaveResult> {
        require(entry.cents > 0 && entry.category.isNotBlank())
        LocalDate.parse(entry.date)
        val id = entry.id.takeUnless { it == 0L }
        if (!acceptDuplicate && dao.hasDuplicate(entry.date, entry.cents, id)) {
            return@atomic SaveResult.PossibleDuplicate
        }
        val row = with(entry) {
            EntryRow(
                entry.id,
                cents,
                category,
                note,
                date,
                income,
                description
            )
        }
        if (id == null) SaveResult.Saved(dao.insert(row)) else {
            check(dao.update(row) == 1)
            SaveResult.Saved(id)
        }
    }

    override suspend fun delete(id: Long) = atomic { check(dao.delete(id) == 1) }

    override suspend fun budget(category: String, cents: Long) = atomic {
        require(category.isNotBlank() && cents >= 0)
        require(category in categories()) { "Category not found" }
        dao.setBudget(BudgetRow(category, cents))
    }

    override suspend fun removeBudget(category: String) = atomic {
        require(category.isNotBlank())
        store.removeBudget(category)
    }

    override suspend fun postDue(today: LocalDate) = atomic { store.generateDue(today) }

    override suspend fun saveRule(rule: RecurringRule, updatePosted: Boolean) = atomic {
        with(rule) {
            require(cents > 0 && category.isNotBlank())
            require(frequency in (if (income) recurringIncomeFrequencies else recurringExpenseFrequencies))
            val first = LocalDate.parse(start)
            endDate?.let { require(!LocalDate.parse(it).isBefore(first)) }
            if (id == 0L) store.addRule(cents, category, note, start, frequency, endDate, income)
            else {
                val old = dao.rules().single { it.id == id }
                require(old.income == income)
                store.updateRule(old, cents, category, note, start, frequency, endDate)
                // Fix #2: Option to update posted entries
                if (updatePosted) {
                    store.updatePostedEntries(old, cents, category, note)
                }
            }
        }
        store.generateDue()
    }

    override suspend fun activate(id: Long, active: Boolean) = atomic {
        store.toggleRule(id, active)
        if (active) store.generateDue()
    }

    override suspend fun deleteRule(id: Long, deletePosted: Boolean) = atomic { store.deleteRule(id, deletePosted) }

    override suspend fun postedCount(ruleId: Long) = atomic { store.postedCount(ruleId) }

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
            if (hadNoChildren && name != com.app.walletiq.core.model.otherChildOf(parent)) {
                store.ensureOtherChild(parent)
            }
        }
    }

    override suspend fun deleteCategory(name: String, replacement: String?) = atomic {
        val names = categories()
        require(name in names)
        require(replacement == null || com.app.walletiq.core.model.isBudgetable(replacement, names))
        store.deleteCategory(name, names, replacement)
    }

    override suspend fun setCategoryIcon(name: String, iconKey: String) = atomic {
        val names = categories() + categoryCatalog.incomeTypes
        require(name in names) { "Category not found" }
        require(iconKey in allIconKeys) { "Invalid icon key" }
        check(store.setCategoryIcon(name, iconKey))
    }

    override suspend fun resetCategoryIcon(name: String) = atomic {
        val names = categories() + categoryCatalog.incomeTypes
        require(name in names) { "Category not found" }
        check(store.resetCategoryIcon(name))
    }

    override suspend fun backup() = atomic { store.backup() }
    override suspend fun restore(json: String) = atomic { store.restore(json) }

    override suspend fun counts() = atomic { store.counts() }
    override suspend fun isEmpty() = atomic { store.isEmpty() }
    override suspend fun eraseAll() = atomic { store.clearAll() }
}
