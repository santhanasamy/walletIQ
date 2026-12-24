package com.app.walletiq.feature.categories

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
import com.app.walletiq.core.model.isCategoryNameValid
import com.app.walletiq.core.model.categoryKey
import com.app.walletiq.core.model.defaultCategoryIcon
import java.time.LocalDate
import java.time.YearMonth

import com.app.walletiq.core.data.LedgerDocuments

internal enum class CategoryTarget { Settings, Transaction, Plan }

internal data class CategoryDraft(
    val target: CategoryTarget, val original: String?, val requireParent: Boolean,
    val icon: String, val input: String = original?.substringAfterLast(" › ").orEmpty(),
    val parent: String = original?.substringBefore(" › ", "").orEmpty(),
    val saving: Boolean = false, val error: UiText? = null
) {
    val leaf = input.trim()
    val name = if (parent.isEmpty()) leaf else "$parent › $leaf"
    fun problem(categories: List<String>) = when {
        leaf.isEmpty() -> null
        !isCategoryNameValid(leaf) || "›" in leaf -> UiText.Res(R.string.category_error_invalid_name)
        categories.any { it != original && categoryKey(it) == categoryKey(name) } -> UiText.Res(R.string.category_error_duplicate)
        else -> error
    }
    fun valid(categories: List<String>) = !saving && leaf.isNotEmpty() &&
        copy(error = null).problem(categories) == null && (!requireParent || parent.isNotEmpty())
}

@HiltViewModel
internal class CategoryViewModel @Inject constructor(
    private val repository: LedgerRepository, private val documents: LedgerDocuments
) : ViewModel() {
    private val draft = MutableStateFlow<CategoryDraft?>(null)
    val state = draft.asStateFlow()
    private val saved = Channel<CategoryDraft>(Channel.BUFFERED)
    val events = saved.receiveAsFlow()

    fun open(target: CategoryTarget, original: String? = null, child: Boolean = false, icon: String? = null) {
        draft.value = CategoryDraft(target, original, child, icon ?: defaultCategoryIcon(original.orEmpty()))
    }
    fun edit(next: CategoryDraft) {
        if (draft.value?.saving == false) draft.value = next.copy(error = null)
    }
    fun close() { if (draft.value?.saving != true) draft.value = null }

    fun save(categories: List<String>) {
        val d = draft.value ?: return
        if (!d.valid(categories)) return
        draft.value = d.copy(saving = true)
        viewModelScope.launch {
            val result = repository.saveCategory(d.original, d.name, d.icon)
            if (result.isFailure) {
                draft.value = d.copy(error = UiText.Res(R.string.category_error_save))
                return@launch
            }
            val warning = if (d.original != null && documents.rename(d.original, d.name).isFailure)
                UiText.Res(R.string.category_saved_reminder) else null
            draft.value = null
            saved.send(d.copy(error = warning))
        }
    }
}
