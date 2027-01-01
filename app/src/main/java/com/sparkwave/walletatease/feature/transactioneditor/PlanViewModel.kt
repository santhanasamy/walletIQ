package com.sparkwave.walletatease.feature.transactioneditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.domain.repository.*
import java.time.LocalDate
import java.time.YearMonth


internal data class OverAllocationWarning(
    val parentCategory: String,
    val parentBudget: Long,
    val allocated: Long,
    val overBy: Long
)

internal data class PlanDraft(
    val rule: RecurringRule?, val income: Boolean?, val category: String,
    val amount: String = rule?.let { java.math.BigDecimal.valueOf(it.cents, 2).toPlainString() }.orEmpty(),
    val note: String = rule?.note.orEmpty(), val date: String = rule?.start ?: LocalDate.now().toString(),
    val frequency: String = rule?.frequency ?: "Monthly", val endDate: String = rule?.endDate.orEmpty(),
    val saving: Boolean = false, val error: UiText? = null, val existing: Long? = null,
    val overAllocationWarning: OverAllocationWarning? = null,
    val postedCount: Int = 0, val updatePosted: Boolean = false
) {
    private val start = runCatching { LocalDate.parse(date) }.getOrNull()
    private val end = runCatching { LocalDate.parse(endDate) }.getOrNull()
    val validDates = start != null && (endDate.isBlank() || (end != null && end >= start))
    val cents = parseCents(amount)
    val valid = !saving && cents != null && (income == null || validDates) && (income == true || category.isNotEmpty())
    val scheduleChanged = rule != null && (rule.start != date || rule.frequency != frequency || rule.endDate != endDate)
}

@HiltViewModel
internal class PlanViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val draft = MutableStateFlow<PlanDraft?>(null)
    val state = draft.asStateFlow()

    private val _newRuleSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val newRuleSaved = _newRuleSaved.asSharedFlow()

    fun open(first: String, income: Boolean? = null, rule: RecurringRule? = null, postedCount: Int = 0) {
        val category = rule?.category ?: if (income == true) {
            com.sparkwave.walletatease.core.model.categoryCatalog.incomeTypes.firstOrNull() ?: "Salary"
        } else first
        draft.value = PlanDraft(rule, income, category, postedCount = postedCount)
    }

    fun openBudget(category: String, current: Long?) {
        draft.value = PlanDraft(
            rule = null,
            income = null,
            category = category,
            amount = current?.let { java.math.BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty(),
            existing = current
        )
    }

    fun edit(value: PlanDraft) {
        if (draft.value?.saving == false) draft.value = value.copy(error = null)
    }

    fun close() { if (draft.value?.saving != true) draft.value = null }

    fun save() {
        val d = draft.value ?: return
        val cents = d.cents ?: return
        if (!d.valid) return

        // For budgets, check for over-allocation before saving
        if (d.income == null && d.category != com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET) {
            viewModelScope.launch {
                val ledger = repository.ledger.first().getOrNull()
                if (ledger == null) {
                    draft.value = d.copy(error = UiText.Res(R.string.plan_error_save_failed))
                    return@launch
                }
                val warning = checkOverAllocation(d.category, cents, ledger.budgets, ledger.categories)
                if (warning != null) {
                    // Show warning and wait for confirmation
                    draft.value = d.copy(overAllocationWarning = warning)
                } else {
                    // No warning, proceed with save
                    performSave(d, cents)
                }
            }
            return
        }

        // Not a budget, proceed with save
        performSave(d, cents)
    }

    fun confirmSave() {
        val d = draft.value ?: return
        val cents = d.cents ?: return
        if (!d.valid) return
        // Clear warning and save
        draft.value = d.copy(overAllocationWarning = null)
        performSave(d, cents)
    }

    fun cancelOverAllocation() {
        val d = draft.value ?: return
        // Clear warning but keep dialog open with the amount
        draft.value = d.copy(overAllocationWarning = null)
    }

    private fun performSave(d: PlanDraft, cents: Long) {
        draft.value = d.copy(saving = true)
        viewModelScope.launch {
            val result = if (d.income == null) repository.budget(d.category, cents)
            else repository.saveRule(RecurringRule(d.rule?.id ?: "", cents,
                d.category, d.note, d.date, d.frequency,
                d.rule?.active ?: true, d.endDate.ifBlank { null }, d.income, d.rule?.effectiveOn), d.updatePosted)
            if (result.isSuccess) {
                val wasNew = d.income != null && d.rule == null
                draft.value = null
                // Emit event when a NEW recurring rule is saved
                if (wasNew) {
                    _newRuleSaved.tryEmit(Unit)
                }
            } else {
                draft.value = d.copy(saving = false, error = UiText.Res(R.string.plan_error_save_failed))
            }
        }
    }

    /**
     * Checks if setting a budget creates or increases over-allocation.
     * Returns a warning if A > B and the over-allocation is new or growing.
     */
    private fun checkOverAllocation(
        category: String,
        newBudget: Long,
        currentBudgets: Map<String, Long>,
        categories: List<String>
    ): OverAllocationWarning? {
        // Check if this is a parent or a child
        val isChild = " › " in category

        if (isChild) {
            // Setting a child budget: check if parent will be over-allocated
            val parent = category.substringBefore(" › ")
            val children = categories.filter { it.startsWith("$parent › ") }

            // Compute new A (allocated): sum of all child budgets after this change
            val newAllocated = children.sumOf { child ->
                if (child == category) newBudget else (currentBudgets[child] ?: 0L)
            }

            // Compute B (parent budget): explicit or implicit
            val explicitParentBudget = currentBudgets[parent]
            val parentBudget = explicitParentBudget ?: newAllocated

            // Compute old A for comparison
            val oldAllocated = children.sumOf { currentBudgets[it] ?: 0L }
            val oldUnallocated = (explicitParentBudget ?: oldAllocated) - oldAllocated

            // Check if we're creating or increasing over-allocation
            val newUnallocated = parentBudget - newAllocated
            if (newUnallocated < 0 && newUnallocated < oldUnallocated) {
                return OverAllocationWarning(
                    parentCategory = parent,
                    parentBudget = parentBudget,
                    allocated = newAllocated,
                    overBy = -newUnallocated
                )
            }
        } else {
            // Setting a parent budget: check if it's below allocated
            val children = categories.filter { it.startsWith("$category › ") }
            val allocated = children.sumOf { currentBudgets[it] ?: 0L }

            // Compute old unallocated
            val oldParentBudget = currentBudgets[category] ?: allocated
            val oldUnallocated = oldParentBudget - allocated

            // Check if we're creating or increasing over-allocation
            val newUnallocated = newBudget - allocated
            if (newUnallocated < 0 && newUnallocated < oldUnallocated) {
                return OverAllocationWarning(
                    parentCategory = category,
                    parentBudget = newBudget,
                    allocated = allocated,
                    overBy = -newUnallocated
                )
            }
        }

        return null
    }

    fun removeBudget() {
        val d = draft.value ?: return
        if (d.saving) return
        draft.value = d.copy(saving = true)
        viewModelScope.launch {
            val result = repository.removeBudget(d.category)
            draft.value = if (result.isSuccess) null else d.copy(saving = false, error = UiText.Res(R.string.plan_error_save_failed))
        }
    }
}
