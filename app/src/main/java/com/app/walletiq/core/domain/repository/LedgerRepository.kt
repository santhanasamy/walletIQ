package com.app.walletiq.core.domain.repository

import com.app.walletiq.core.domain.backup.BackupCounts
import com.app.walletiq.core.model.*
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

internal sealed interface SaveResult {
    data class Saved(val id: String) : SaveResult
    data object PossibleDuplicate : SaveResult
}

internal interface LedgerRepository {
    val ledger: Flow<Result<Ledger>>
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
}

internal interface ChartPreferences {
    fun observe(key: String): Flow<Result<String?>>
    suspend fun select(key: String, mode: String): Result<Unit>
}
