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
import com.app.walletiq.core.model.categoryCatalog
import java.time.LocalDate
import java.time.YearMonth

internal fun parseCents(s: String): Long? { val v=s.trim().toBigDecimalOrNull() ?: return null; if(v<=java.math.BigDecimal.ZERO || v.scale()>2) return null; return try { v.movePointRight(2).longValueExact() } catch(_:Exception) { null } }

internal data class Draft(
    val id: Long?, val amount: String, val category: String, val note: String,
    val date: String, val income: Boolean, val description: String,
    val expenseCategory: String = "",
    val incomeType: String = "",
    val saving: Boolean = false, val duplicate: Boolean = false,
    val another: Boolean = false, val error: UiText? = null
) {
    val cents = parseCents(amount)
    val validDate = runCatching { LocalDate.parse(date) }.isSuccess
    val valid = !saving && !duplicate && cents != null && validDate && (income || category.isNotBlank())
}

@HiltViewModel
internal class EditorViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val draft = MutableStateFlow<Draft?>(null)
    val state = draft.asStateFlow()
    private val notifications = Channel<UiText>(Channel.BUFFERED)
    val events = notifications.receiveAsFlow()

    fun open(item: Entry?, income: Boolean, date: String?, category: String) {
        if (draft.value?.saving == true) return
        val isIncome = item?.income ?: income
        val expenseCat = if (item != null && !item.income) item.category else category
        val incomeCat = if (item != null && item.income) {
            // Editing existing income: keep the category (even if legacy "Income")
            item.category
        } else if (isIncome) {
            // New income: default to first income type
            categoryCatalog.incomeTypes.firstOrNull() ?: "Income"
        } else {
            ""
        }
        draft.value = Draft(item?.id, item?.let { java.math.BigDecimal.valueOf(it.cents, 2).toPlainString() }.orEmpty(),
            if (isIncome) incomeCat else expenseCat, item?.note.orEmpty(),
            item?.date ?: date ?: LocalDate.now().toString(), isIncome, item?.description.orEmpty(),
            expenseCategory = expenseCat, incomeType = incomeCat)
    }

    fun edit(value: Draft) {
        if (draft.value?.saving == false) draft.value = value.copy(error = null)
    }

    fun close() {
        if (draft.value?.saving != true) draft.value = null
    }

    fun save(another: Boolean, confirm: Boolean = false) {
        val d = draft.value ?: return
        if (d.saving || confirm != d.duplicate || !d.copy(duplicate = false).valid) return
        val entry = Entry(d.id ?: 0L, d.cents ?: return, d.category,
            d.note, d.date, d.income, d.description)
        draft.value = d.copy(saving = true)
        viewModelScope.launch {
            when (repository.save(entry, confirm).getOrNull()) {
                SaveResult.PossibleDuplicate -> draft.value = d.copy(duplicate = true, another = another)
                is SaveResult.Saved -> {
                    draft.value = if (another) d.copy(id = null, amount = "", note = "", description = "",
                        duplicate = false, error = null, another = false) else null
                    notifications.send(UiText.Res(R.string.editor_transaction_saved))
                }
                null -> draft.value = d.copy(duplicate = false, error = UiText.Res(R.string.editor_error_save_failed))
            }
        }
    }

    fun discardDuplicate() {
        val d = draft.value ?: return
        if (!d.duplicate || d.saving) return
        if (d.id == null) return close()
        draft.value = d.copy(saving = true)
        viewModelScope.launch {
            draft.value = if (repository.delete(d.id).isSuccess) null
                else d.copy(duplicate = false, error = UiText.Res(R.string.editor_error_delete_failed))
        }
    }
}
