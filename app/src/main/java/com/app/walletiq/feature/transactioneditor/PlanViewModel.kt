package com.app.walletiq.feature.transactioneditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.walletiq.R
import com.app.walletiq.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import com.app.walletiq.*
import com.app.walletiq.core.domain.repository.*
import java.time.LocalDate
import java.time.YearMonth


internal data class PlanDraft(
    val rule: RecurringRule?, val income: Boolean?, val category: String,
    val amount: String = rule?.let { java.math.BigDecimal.valueOf(it.cents, 2).toPlainString() }.orEmpty(),
    val note: String = rule?.note.orEmpty(), val date: String = rule?.start ?: LocalDate.now().toString(),
    val frequency: String = rule?.frequency ?: "Monthly", val endDate: String = rule?.endDate.orEmpty(),
    val saving: Boolean = false, val error: UiText? = null, val existing: Long? = null
) {
    private val start = runCatching { LocalDate.parse(date) }.getOrNull()
    private val end = runCatching { LocalDate.parse(endDate) }.getOrNull()
    val validDates = start != null && (endDate.isBlank() || (end != null && end >= start))
    val cents = parseCents(amount)
    val valid = !saving && cents != null && (income == null || validDates) && (income == true || category.isNotEmpty())
}

@HiltViewModel
internal class PlanViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val draft = MutableStateFlow<PlanDraft?>(null)
    val state = draft.asStateFlow()

    fun open(first: String, income: Boolean? = null, rule: RecurringRule? = null) {
        draft.value = PlanDraft(rule, income, rule?.category ?: first)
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
        draft.value = d.copy(saving = true)
        viewModelScope.launch {
            val result = if (d.income == null) repository.budget(d.category, cents)
            else repository.saveRule(RecurringRule(d.rule?.id ?: 0L, cents,
                if (d.income) "Income" else d.category, d.note, d.date, d.frequency,
                d.rule?.active ?: true, d.endDate.ifBlank { null }, d.income, d.rule?.effectiveOn))
            draft.value = if (result.isSuccess) null else d.copy(error = UiText.Res(R.string.plan_error_save_failed))
        }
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
