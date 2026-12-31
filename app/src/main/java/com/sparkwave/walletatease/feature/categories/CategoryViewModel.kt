package com.sparkwave.walletatease.feature.categories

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
import com.sparkwave.walletatease.core.model.isCategoryNameValid
import com.sparkwave.walletatease.core.model.categoryKey
import com.sparkwave.walletatease.core.model.defaultCategoryIcon
import com.sparkwave.walletatease.core.model.resolveIconKey
import java.time.LocalDate
import java.time.YearMonth

import com.sparkwave.walletatease.core.data.LedgerDocuments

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

    /**
     * Save path for Manage Categories sheet that doesn't open the legacy dialog.
     * Returns error message on failure, null on success.
     */
    suspend fun saveFromSheet(
        original: String?,
        parent: String?,
        leaf: String,
        iconKey: String,
        categories: List<String>
    ): UiText? {
        // Validate leaf name
        val trimmedLeaf = leaf.trim()
        if (trimmedLeaf.isEmpty()) {
            return UiText.Res(R.string.category_error_empty_name)
        }
        if (!isCategoryNameValid(trimmedLeaf) || "›" in trimmedLeaf) {
            return UiText.Res(R.string.category_error_invalid_name)
        }

        // Build full name
        val fullName = if (parent.isNullOrEmpty()) trimmedLeaf else "$parent › $trimmedLeaf"

        // Check for duplicates
        if (categories.any { it != original && categoryKey(it) == categoryKey(fullName) }) {
            return UiText.Res(R.string.category_error_duplicate)
        }

        // If name unchanged, only update icon if changed
        if (original == fullName) {
            // Icon-only change
            val currentIconKey = iconKey.takeIf { resolveIconKey(it) != null }
            if (currentIconKey != null) {
                val result = repository.setCategoryIcon(fullName, currentIconKey)
                return if (result.isFailure) UiText.Res(R.string.category_error_save) else null
            }
            // No changes at all
            return null
        }

        // Save category with new name
        val result = repository.saveCategory(original, fullName, iconKey)
        if (result.isFailure) {
            return UiText.Res(R.string.category_error_save)
        }

        // Rename documents if needed
        if (original != null && documents.rename(original, fullName).isFailure) {
            return UiText.Res(R.string.category_saved_reminder)
        }

        return null
    }

    /**
     * Change icon only, for income types or when user just changes icon.
     */
    suspend fun changeIconFromSheet(name: String, iconKey: String): UiText? {
        val resolvedKey = resolveIconKey(iconKey) ?: return UiText.Res(R.string.category_error_invalid_icon)
        val result = repository.setCategoryIcon(name, resolvedKey)
        return if (result.isFailure) UiText.Res(R.string.category_error_save) else null
    }
}
