package com.sparkwave.walletatease.feature.transactioneditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.core.ui.expenseMoney
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.domain.repository.*
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.trip.Split
import com.sparkwave.walletatease.core.model.trip.SplitMode
import com.sparkwave.walletatease.core.model.trip.SplitResult
import com.sparkwave.walletatease.core.model.trip.SplitRules
import com.sparkwave.walletatease.core.model.trip.SplitSpec
import java.time.LocalDate
import java.time.YearMonth

internal fun parseCents(s: String): Long? { val v=s.trim().toBigDecimalOrNull() ?: return null; if(v<=java.math.BigDecimal.ZERO || v.scale()>2) return null; return try { v.movePointRight(2).longValueExact() } catch(_:Exception) { null } }

internal data class Draft(
    val id: String?, val amount: String, val category: String, val note: String,
    val date: String, val income: Boolean, val description: String,
    val expenseCategory: String = "",
    val incomeType: String = "",
    val saving: Boolean = false, val duplicate: Boolean = false,
    val another: Boolean = false, val error: UiText? = null,
    // Trip fields
    val paidByMemberId: String = "",
    val splitMode: SplitMode = SplitMode.EQUAL,
    val splitParticipants: Set<String> = emptySet(),
    val splitValues: Map<String, String> = emptyMap()
) {
    val cents = parseCents(amount)
    val validDate = runCatching { LocalDate.parse(date) }.isSuccess

    /**
     * Validate split state.
     * Returns the validation error or null if valid.
     */
    fun splitError(members: List<Member>): UiText? {
        if (paidByMemberId.isBlank()) return null // Not a trip entry
        if (splitParticipants.isEmpty()) return UiText.Res(R.string.editor_trip_split_no_participants)

        val totalCents = cents ?: return null

        return when (splitMode) {
            SplitMode.NONE, SplitMode.EQUAL -> null
            SplitMode.EXACT -> {
                val sum = splitParticipants.sumOf { parseCents(splitValues[it] ?: "0") ?: 0L }
                if (sum != totalCents) {
                    val diff = totalCents - sum
                    UiText.Res(
                        if (diff > 0) R.string.editor_trip_split_exact_remaining
                        else R.string.editor_trip_split_exact_overflow,
                        listOf(expenseMoney(java.math.BigDecimal.valueOf(kotlin.math.abs(diff))))
                    )
                } else null
            }
            SplitMode.PERCENT -> {
                val sum = splitParticipants.sumOf { splitValues[it]?.toLongOrNull() ?: 0L }
                if (sum != 100L) {
                    UiText.Res(R.string.editor_trip_split_percent_invalid, listOf(sum.toString()))
                } else null
            }
            SplitMode.SHARES -> {
                val invalid = splitParticipants.any {
                    val weight = splitValues[it]?.toLongOrNull() ?: 0L
                    weight < 1
                }
                if (invalid) UiText.Res(R.string.editor_trip_split_shares_invalid) else null
            }
        }
    }

    fun valid(isTripLedger: Boolean, members: List<Member>): Boolean {
        val baseValid = !saving && !duplicate && cents != null && validDate && (income || category.isNotBlank())
        if (!baseValid) return false
        if (!isTripLedger || paidByMemberId.isBlank()) return true
        return splitError(members) == null
    }
}

@HiltViewModel
internal class EditorViewModel @Inject constructor(private val repository: LedgerRepository) : ViewModel() {
    private val draft = MutableStateFlow<Draft?>(null)
    val state = draft.asStateFlow()
    private val notifications = Channel<UiText>(Channel.BUFFERED)
    val events = notifications.receiveAsFlow()
    private val _newEntrySaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val newEntrySaved = _newEntrySaved.asSharedFlow()

    /**
     * Open the editor.
     * @param item Entry to edit, or null for new entry
     * @param income Whether this is an income entry (for new entries)
     * @param date Initial date (for new entries)
     * @param category Initial category (for new entries)
     * @param isTripLedger Whether the active ledger is a trip
     * @param currentMemberId The current user's member ID in the trip (empty if not a trip)
     * @param members Trip members (empty if not a trip)
     */
    fun open(
        item: Entry?,
        income: Boolean,
        date: String?,
        category: String,
        isTripLedger: Boolean = false,
        currentMemberId: String = "",
        members: List<Member> = emptyList()
    ) {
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

        // Load trip entry splits if editing
        if (isTripLedger && item?.id != null) {
            viewModelScope.launch {
                val entryWithSplits = repository.getEntrySplits(item.id).getOrNull()
                if (entryWithSplits != null) {
                    val splitParticipants = entryWithSplits.splits.map { it.memberId }.toSet()
                    val splitValues = when (entryWithSplits.splitMode) {
                        SplitMode.EXACT -> entryWithSplits.splits.associate {
                            it.memberId to java.math.BigDecimal.valueOf(it.shareCents, 2).toPlainString()
                        }
                        SplitMode.PERCENT, SplitMode.SHARES -> entryWithSplits.splits.associate {
                            it.memberId to it.shareWeight.toString()
                        }
                        else -> emptyMap()
                    }

                    draft.value = Draft(
                        item.id,
                        java.math.BigDecimal.valueOf(item.cents, 2).toPlainString(),
                        if (isIncome) incomeCat else expenseCat,
                        item.note,
                        item.date,
                        isIncome,
                        item.description,
                        expenseCategory = expenseCat,
                        incomeType = incomeCat,
                        paidByMemberId = entryWithSplits.paidByMemberId ?: currentMemberId,
                        splitMode = entryWithSplits.splitMode,
                        splitParticipants = splitParticipants,
                        splitValues = splitValues
                    )
                } else {
                    // No splits found, default to new trip entry
                    setDefaultTripDraft(item, isIncome, incomeCat, expenseCat, date, isTripLedger, currentMemberId, members)
                }
            }
        } else {
            setDefaultTripDraft(item, isIncome, incomeCat, expenseCat, date, isTripLedger, currentMemberId, members)
        }
    }

    private fun setDefaultTripDraft(
        item: Entry?,
        isIncome: Boolean,
        incomeCat: String,
        expenseCat: String,
        date: String?,
        isTripLedger: Boolean,
        currentMemberId: String,
        members: List<Member>
    ) {
        draft.value = Draft(
            item?.id,
            item?.let { java.math.BigDecimal.valueOf(it.cents, 2).toPlainString() }.orEmpty(),
            if (isIncome) incomeCat else expenseCat,
            item?.note.orEmpty(),
            item?.date ?: date ?: LocalDate.now().toString(),
            isIncome,
            item?.description.orEmpty(),
            expenseCategory = expenseCat,
            incomeType = incomeCat,
            paidByMemberId = if (isTripLedger) currentMemberId else "",
            splitMode = SplitMode.EQUAL,
            splitParticipants = if (isTripLedger) members.map { it.id }.toSet() else emptySet()
        )
    }

    fun edit(value: Draft) {
        if (draft.value?.saving == false) draft.value = value.copy(error = null)
    }

    fun close() {
        if (draft.value?.saving != true) draft.value = null
    }

    /**
     * Save the entry.
     * @param another Whether to stay open for another entry after saving
     * @param confirm Whether to confirm saving a duplicate
     * @param isTripLedger Whether the active ledger is a trip
     * @param members Trip members (for validation)
     */
    fun save(another: Boolean, confirm: Boolean = false, isTripLedger: Boolean = false, members: List<Member> = emptyList()) {
        val d = draft.value ?: return
        if (d.saving || confirm != d.duplicate || !d.copy(duplicate = false).valid(isTripLedger, members)) return

        val entry = com.sparkwave.walletatease.core.model.Entry(d.id ?: "", d.cents ?: return, d.category,
            d.note, d.date, d.income, d.description)
        draft.value = d.copy(saving = true)

        viewModelScope.launch {
            val result = if (isTripLedger && d.paidByMemberId.isNotBlank()) {
                // Trip entry: calculate splits and save
                val splits = calculateSplits(d, d.cents ?: return@launch)
                if (splits.isEmpty()) {
                    draft.value = d.copy(saving = false, error = UiText.Res(R.string.editor_trip_split_calculation_failed))
                    return@launch
                }
                repository.saveTripEntry(entry, d.paidByMemberId, splits, confirm)
            } else {
                // Regular entry
                repository.save(entry, confirm)
            }

            when (result.getOrNull()) {
                SaveResult.PossibleDuplicate -> draft.value = d.copy(duplicate = true, another = another)
                is SaveResult.Saved -> {
                    val wasNew = d.id == null
                    draft.value = if (another) d.copy(id = null, amount = "", note = "", description = "",
                        duplicate = false, error = null, another = false) else null
                    notifications.send(UiText.Res(R.string.editor_transaction_saved))
                    // Emit event when a NEW entry is saved and editor is closing
                    if (wasNew && !another) {
                        _newEntrySaved.tryEmit(Unit)
                    }
                }
                null -> draft.value = d.copy(duplicate = false, error = UiText.Res(R.string.editor_error_save_failed))
            }
        }
    }

    private fun calculateSplits(d: Draft, totalCents: Long): List<Split> {
        val specs = d.splitParticipants.map { memberId ->
            val value = when (d.splitMode) {
                SplitMode.EXACT -> parseCents(d.splitValues[memberId] ?: "0") ?: 0L
                SplitMode.PERCENT, SplitMode.SHARES -> d.splitValues[memberId]?.toLongOrNull() ?: 0L
                else -> 0L
            }
            SplitSpec(memberId, value)
        }

        val result = when (d.splitMode) {
            SplitMode.EQUAL -> SplitRules.splitEqually(totalCents, d.splitParticipants.toList())
            SplitMode.EXACT -> SplitRules.splitExact(totalCents, specs)
            SplitMode.PERCENT -> SplitRules.splitByPercent(totalCents, specs)
            SplitMode.SHARES -> SplitRules.splitByShares(totalCents, specs)
            SplitMode.NONE -> SplitResult.Success(emptyList())
        }

        return when (result) {
            is SplitResult.Success -> result.splits
            is SplitResult.ValidationError -> emptyList()
        }
    }

    /**
     * Compute the split amount in cents for each participant in real-time.
     * Returns a map of memberId to computed share amount.
     * Used by UI to show live split amounts as the user edits.
     */
    fun computeSplitAmounts(members: List<Member>): Map<String, Long> {
        val d = draft.value ?: return emptyMap()
        val totalCents = d.cents ?: return emptyMap()
        if (d.splitParticipants.isEmpty()) return emptyMap()

        val splits = calculateSplits(d, totalCents)
        return splits.associate { it.memberId to it.shareCents }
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
