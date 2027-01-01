package com.sparkwave.walletatease.feature.main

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
import com.sparkwave.walletatease.feature.reports.monthlyForecast
import com.sparkwave.walletatease.feature.reports.nextRecurringDate
import java.time.LocalDate
import java.time.YearMonth

import androidx.lifecycle.SavedStateHandle
import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.data.ReadOnlyLedgerException
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.data.backup.ExportScope
import com.sparkwave.walletatease.core.data.backup.RescueOutcome
import com.sparkwave.walletatease.core.domain.backup.BackupKind
import com.sparkwave.walletatease.core.model.LedgerData
import com.sparkwave.walletatease.core.model.budgetSpending
import com.sparkwave.walletatease.core.model.budgetGroups
import com.sparkwave.walletatease.feature.categories.categoryBudgetSpending
import com.sparkwave.walletatease.feature.categories.orderedCategories
import com.sparkwave.walletatease.feature.transactions.TxFilter
import com.sparkwave.walletatease.feature.transactions.TxRange
import com.sparkwave.walletatease.feature.transactions.filterTransactions
import java.util.Locale
import java.time.format.DateTimeFormatter

internal data class BudgetComparison(val category: String, val actual: Long, val limit: java.math.BigDecimal)
internal data class Schedule(val rule: RecurringRule, val next: LocalDate?, val postedCount: Int = 0)

internal data class Report(val months: Int, val current: YearMonth, val start: YearMonth,
    val spending: Map<String, Long>, val series: List<Pair<String, Long>>, val income: Long, val expenses: Long,
    val comparisons: List<BudgetComparison>)

internal fun report(ledger: LedgerData, current: YearMonth, months: Int): Report {
    val entries = ledger.entries
    val start = current.minusMonths(months.toLong() - 1)
    val end = current.plusMonths(1)
    val filtered = run {
        entries.filter { it.date >= start.atDay(1).toString() && it.date < end.atDay(1).toString() }
    }
    val expense = filtered.filterNot(Entry::income)
    val spending = expense.groupingBy(Entry::category).fold(0L) { total, entry -> total + entry.cents }
    val byMonth = expense.groupingBy { it.date.take(7) }.fold(0L) { total, entry -> total + entry.cents }
    val series = List(months) { index ->
        val period = start.plusMonths(index.toLong())
        period.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())) to (byMonth[period.toString()] ?: 0L)
    }
    val remappedSpending = budgetSpending(spending, ledger.categories)
    // Use budgetGroups for parent-level comparisons
    val groups = budgetGroups(ledger.budgets, remappedSpending, orderedCategories(ledger.categories), months)
    val comparisons = groups.filter { it.limit > 0 }.map { group ->
        BudgetComparison(group.parent, group.spent, group.limit.toBigDecimal())
    }
    return Report(months, current, start, spending, series, filtered.filter(Entry::income).sumOf(Entry::cents), expense.sumOf(Entry::cents), comparisons)
}

internal data class ScreenData(val ledger: LedgerData, val month: YearMonth, val threshold: Int,
    val current: YearMonth, val report: Report, val forecasts: List<MonthlyForecast>) {
    val monthly = ledger.entries.filter { it.date.startsWith(month.toString()) }
    val daily = monthly.groupBy(Entry::date)
    val dayTotals = daily.mapValues { (_, items) -> items.filterNot(Entry::income).sumOf(Entry::cents) }
    fun matches(search: String) = if (search.isBlank()) ledger.entries else ledger.entries.filter {
        it.note.contains(search, true) || it.description.contains(search, true) || it.category.contains(search, true)
    }
    /** The Transactions tab list: the search matches inside the range filter. */
    fun filtered(filter: TxFilter, search: String, today: LocalDate): List<Entry> = filterTransactions(matches(search), filter, today)
    val spending = monthly.filterNot(Entry::income).groupingBy(Entry::category).fold(0L) { sum, item -> sum + item.cents }
    // Compute posted counts: occurrences whose entry still exists
    val entryIds = ledger.entries.map { it.id }.toSet()
    val postedCounts = ledger.occurrences.filter { it.entryId in entryIds }.groupingBy { it.ruleId }.eachCount()
    val schedules = ledger.rules.map { rule ->
        Schedule(rule, if (rule.active) nextRecurringDate(rule) else null, postedCounts[rule.id] ?: 0)
    }.groupBy { it.rule.income }
    val used = (ledger.categories + ledger.budgets.keys).associateWith {
        categoryBudgetSpending(
            it,
            budgetSpending(spending, ledger.categories)
        )
    }
    // Use budgetGroups for parent-level warnings (parent to (spent, limit))
    val remappedSpending = budgetSpending(spending, ledger.categories)
    val groups = budgetGroups(ledger.budgets, remappedSpending, orderedCategories(ledger.categories), 1)
    val warnings = groups.filter { group ->
        group.limit > 0 && group.spent.toDouble() / group.limit >= threshold / 100.0
    }.associate { it.parent to (it.spent to it.limit) }
    val income = monthly.filter(Entry::income).sumOf(Entry::cents)
    val total = spending.values.sum()
    val limits = ledger.budgets.values.sum()
    val previous = ledger.entries.filter { !it.income && it.date.startsWith(month.minusMonths(1).toString()) }.sumOf(Entry::cents)
    val linked = ledger.entries.filterNot(Entry::income).map { it.category }.toSet() +
        ledger.rules.filterNot(RecurringRule::income).map { it.category } + ledger.budgets.keys
}

internal sealed interface LedgerState {
    data object Loading : LedgerState
    data object Error : LedgerState
    data class Ready(val data: ScreenData) : LedgerState
}

@HiltViewModel
internal class LedgerViewModel @Inject constructor(
    private val repository: LedgerRepository,
    private val documents: LedgerDocuments,
    private val backups: BackupService,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val retryCount = MutableStateFlow(0)
    private val current = MutableStateFlow(LocalDate.now())
    private val month = saved.getStateFlow("month", YearMonth.from(current.value).toString())
    private val range = saved.getStateFlow("range", 1)
    private val threshold = MutableStateFlow(80)
    private val notices = Channel<UiText>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()
    private val restore = MutableStateFlow<String?>(null)
    val confirming = restore.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val owner = MutableStateFlow<String?>(null)
    /** Who the pending restore file belongs to, when that is another account. */
    val restoreOwner: StateFlow<String?> = owner.asStateFlow()

    private val _rescueBackupOutcome = MutableStateFlow<RescueBackupOutcome?>(null)
    val rescueBackupOutcome = _rescueBackupOutcome.asStateFlow()

    private var lastPosted: LocalDate? = null
    private var posting = false

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = retryCount.flatMapLatest {
        combine(repository.ledger, month, range, current, threshold) { result, selected, count, today, alert ->
            val now = YearMonth.from(today)
            val screen: LedgerState = result.fold({ ledger ->
                val forecasts = listOf(now, now.plusMonths(1)).map { target ->
                    monthlyForecast(target, now, ledger.categories, ledger.entries, ledger.rules, ledger.occurrences)
                }
                LedgerState.Ready(ScreenData(ledger, YearMonth.parse(selected), alert, now,
                    report(ledger, now, count), forecasts))
            }, { LedgerState.Error })
            screen
        }.flowOn(Dispatchers.Default).catch { emit(LedgerState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LedgerState.Loading)

    val tab = saved.getStateFlow("tab", 0)
    val page = saved.getStateFlow("page", 0)
    val settingsOpen = saved.getStateFlow("settings", false)
    /** One-shot Settings row to scroll to and highlight (a SETTINGS_FOCUS_* key), cleared once shown. */
    val settingsFocus: StateFlow<String?> = saved.getStateFlow<String?>("settingsFocus", null)
    val categoryEditorOpen = saved.getStateFlow("categoryEditorOpen", false)
    /** The full-screen Trip details page, shown over the tabs while the active ledger is a trip. */
    val tripDetailsOpen = saved.getStateFlow("tripDetails", false)
    /** The id of the ledger shown on the full-screen Ledger Details page (personal or shared), or null. */
    val ledgerDetailsId: StateFlow<String?> = saved.getStateFlow<String?>("ledgerDetails", null)
    val day = saved.getStateFlow("day", LocalDate.now().toString())
    val query = saved.getStateFlow("query", "")
    fun search(value: String) { saved["query"] = value }
    fun selectDay(value: LocalDate) { saved["day"] = value.toString() }
    fun navigate(tab: Int, page: Int = 0) {
        saved["page"] = page
        saved["tab"] = tab
        saved["settings"] = false
        saved["categoryEditorOpen"] = false
        saved["tripDetails"] = false
        saved["ledgerDetails"] = null
    }
    /** Shows Ledger Details for [id]. It does not switch the active ledger. */
    fun openLedgerDetails(id: String) {
        saved["ledgerDetails"] = id
    }
    fun closeLedgerDetails() {
        saved["ledgerDetails"] = null
    }
    fun openTripDetails() {
        saved["tripDetails"] = true
    }
    fun closeTripDetails() {
        saved["tripDetails"] = false
    }
    /** Opens Settings at [page]; [focus] (a SETTINGS_FOCUS_* key) scrolls to and highlights that row. */
    fun openSettings(page: Int = 0, focus: String? = null) {
        saved["settings"] = true
        saved["page"] = page
        saved["categoryEditorOpen"] = false
        saved["settingsFocus"] = focus
    }
    fun closeSettings() {
        saved["settings"] = false
        saved["page"] = 0
        saved["categoryEditorOpen"] = false
        saved["settingsFocus"] = null
    }
    /** The focused Settings row has been scrolled to and highlighted. */
    fun settingsFocusShown() {
        saved["settingsFocus"] = null
    }
    fun openCategoryEditor() {
        saved["categoryEditorOpen"] = true
    }
    fun closeCategoryEditor() {
        saved["categoryEditorOpen"] = false
    }
    fun back() {
        if (ledgerDetailsId.value != null) {
            closeLedgerDetails()
        } else if (tripDetailsOpen.value) {
            closeTripDetails()
        } else if (categoryEditorOpen.value) {
            closeCategoryEditor()
        } else if (settingsOpen.value) {
            if (page.value != 0) saved["page"] = 0
            else closeSettings()
        } else if (tab.value != 0) navigate(0)
    }
    fun retry() { retryCount.value++ }
    fun month(value: YearMonth) { saved["month"] = value.toString() }
    fun range(value: Int) { saved["range"] = value }
    fun threshold(value: Int) { threshold.value = value }

    /** Today from the clock-based state that [resume] refreshes. */
    fun today(): LocalDate = current.value

    fun resume() {
        val today = LocalDate.now()
        current.value = today
        if (posting || lastPosted == today) return
        posting = true
        viewModelScope.launch {
            repository.postDue(today).onSuccess { lastPosted = today }
                .onFailure { notices.send(UiText.Res(R.string.ledger_error_post_recurring)) }
            posting = false
        }
    }

    private fun change(operation: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            operation().onFailure { error ->
                notices.send(UiText.Res(
                    if (error is ReadOnlyLedgerException) R.string.ledger_error_read_only else R.string.ledger_error_save_changes
                ))
            }
        }
    }

    fun delete(id: String) = change { repository.delete(id) }
    fun toggle(id: String, active: Boolean) = change { repository.activate(id, active) }
    fun removeRule(id: String, deletePosted: Boolean = false) = change { repository.deleteRule(id, deletePosted) }
    fun removeCategory(name: String, affected: Set<String>, replacement: String?) = change {
        repository.deleteCategory(name, replacement).onSuccess {
            if (replacement != null && documents.reassign(affected, replacement).isFailure)
                notices.send(UiText.Res(R.string.ledger_category_deleted_reminder))
        }
    }

    fun changeIcon(name: String, iconKey: String) = change {
        repository.setCategoryIcon(name, iconKey)
    }

    fun resetIcon(name: String) = change {
        repository.resetCategoryIcon(name)
    }

    fun export(uri: String, csv: Boolean, currency: String) {
        if (!csv) {
            viewModelScope.launch {
                notices.send(when (val outcome = backups.saveVerified(uri, BackupKind.Backup)) {
                    is RescueOutcome.Verified -> UiText.Res(R.string.ledger_backup_saved)
                    is RescueOutcome.Failed -> outcome.reason
                })
            }
            return
        }
        val data = (state.value as? LedgerState.Ready)?.data ?: return
        viewModelScope.launch {
            val result = documents.write(uri, null, data.ledger.entries, currency)
            notices.send(if (result.isFailure) UiText.Res(R.string.ledger_error_write_file) else UiText.Res(R.string.ledger_csv_exported))
        }
    }

    /** Writes the Transactions tab's visible rows (range filter plus search) as CSV. */
    fun exportFiltered(uri: String, currency: String) {
        val data = (state.value as? LedgerState.Ready)?.data ?: return
        val entries = data.filtered(txFilter.value, query.value, today())
        viewModelScope.launch {
            val result = documents.write(uri, null, entries, currency)
            notices.send(if (result.isFailure) UiText.Res(R.string.ledger_error_write_file) else UiText.Res(R.string.ledger_csv_exported))
        }
    }

    fun saveRescueBackup(uri: String) {
        viewModelScope.launch {
            _rescueBackupOutcome.value = RescueBackupOutcome.Saving
            try {
                val outcome = backups.saveVerified(uri, BackupKind.Rescue)
                _rescueBackupOutcome.value = when (outcome) {
                    is RescueOutcome.Verified -> RescueBackupOutcome.Verified
                    is RescueOutcome.Failed -> RescueBackupOutcome.Failed(outcome.reason)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                _rescueBackupOutcome.value = RescueBackupOutcome.Failed(UiText.Res(R.string.backup_rescue_error_build))
            }
        }
    }

    fun clearRescueBackupOutcome() {
        _rescueBackupOutcome.value = null
    }

    fun read(uri: String) {
        viewModelScope.launch {
            documents.read(uri).onSuccess {
                owner.value = backups.foreignOwner(it)
                restore.value = it
            }
                .onFailure { notices.send(UiText.Res(R.string.ledger_error_invalid_backup)) }
        }
    }

    fun confirmRestore(accept: Boolean) {
        val json = restore.value ?: return
        restore.value = null
        owner.value = null
        if (accept) viewModelScope.launch {
            val result = backups.restore(json)
            notices.send(UiText.Res(when {
                result.isSuccess -> R.string.ledger_restore_complete
                result.exceptionOrNull() is ReadOnlyLedgerException -> R.string.ledger_error_read_only
                else -> R.string.ledger_restore_failed
            }))
        }
    }

    fun fileName(kind: BackupKind): String = backups.fileName(kind)

    /** File name for a Transactions CSV export of [scope]. */
    fun exportFileName(scope: ExportScope): String = backups.fileName(BackupKind.Transactions, scope)

    // ========== Phase 2: Multi-ledger support ==========

    val ledgers = repository.ledgers.map { result ->
        result.getOrElse { emptyList() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** False until the repository's ledger list first emits, so an empty start isn't read as "no ledgers". */
    val ledgersLoaded = repository.ledgers.map { true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** The active ledger id straight from the repository; unlike [activeLedger] it never resolves to null. */
    val activeLedgerId: StateFlow<String> = repository.activeLedgerId

    /**
     * False while the active ledger is read-only for this user (a VIEWER of a shared or trip ledger).
     * Follows ledger switches and role changes pulled by sync. The UI hides add and edit actions with
     * it; the data layer refuses the write either way.
     */
    val canEdit: StateFlow<Boolean> = repository.activeLedgerReadOnly.map { !it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val activeLedger = combine(ledgers, repository.activeLedgerId) { list, activeId ->
        list.find { it.id == activeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val txRangeSaved = saved.getStateFlow<String?>("txFilter", null)
    private val txFromSaved = saved.getStateFlow<String?>("txFrom", null)
    private val txToSaved = saved.getStateFlow<String?>("txTo", null)

    /**
     * The Transactions range filter. With nothing saved it is All Time while a trip is active
     * and This Month otherwise; [selectLedger] clears the saved filter so the default re-applies.
     */
    val txFilter: StateFlow<TxFilter> = combine(txRangeSaved, txFromSaved, txToSaved, activeLedger) { range, from, to, ledger ->
        val fallback = if (ledger?.type == com.sparkwave.walletatease.core.model.LedgerType.TRIP) TxRange.ALL_TIME else TxRange.THIS_MONTH
        TxFilter(
            range = range?.let { name -> TxRange.entries.firstOrNull { it.name == name } } ?: fallback,
            from = from?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            to = to?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TxFilter())

    fun setTxFilter(filter: TxFilter) {
        saved["txFrom"] = filter.from?.toString()
        saved["txTo"] = filter.to?.toString()
        saved["txFilter"] = filter.range.name
    }

    fun selectLedger(ledgerId: String) {
        // Trip details belong to one trip; switching ledgers closes them (reopen with openTripDetails()).
        saved["tripDetails"] = false
        // The range filter belongs to one ledger; clearing it re-applies the default for the new one.
        saved["txFilter"] = null
        saved["txFrom"] = null
        saved["txTo"] = null
        viewModelScope.launch {
            repository.selectLedger(ledgerId)
        }
    }

    /** Phase 2: Debug only. Creates a local shared ledger for testing the switcher. */
    fun createDebugLedger() {
        viewModelScope.launch {
            repository.createDebugLedger(
                name = "Test Shared ${(ledgers.value.count { it.type == com.sparkwave.walletatease.core.model.LedgerType.SHARED } + 1)}",
                emoji = listOf("🏠", "✈️", "🎉", "💼").random()
            ).onSuccess { id ->
                notices.send(UiText.Raw("Debug ledger created: $id"))
            }
        }
    }

    // ========== Plan 3: Trip management ==========

    /**
     * Trip members for the active trip ledger.
     * Empty if the active ledger is not a trip.
     */
    val tripMembers = repository.tripMembers.map { result ->
        result.getOrElse { emptyList() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Trip balances (net balances and suggested transfers).
     * Null if the active ledger is not a trip.
     */
    val tripBalances = repository.tripBalances.map { result ->
        result.getOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Split details of each trip entry, keyed by entry id. Empty outside trips. */
    val tripEntrySplits = repository.tripEntrySplits.map { result ->
        result.getOrElse { emptyMap() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * Trip summary: total spent and per-member paid/share totals.
     * Default values if the active ledger is not a trip or on error.
     */
    val tripSummary = repository.tripSummary.map { result ->
        result.getOrElse { com.sparkwave.walletatease.core.domain.repository.TripSummary() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.sparkwave.walletatease.core.domain.repository.TripSummary())

    /**
     * Trip settlements (all recorded payments between members).
     * Empty if the active ledger is not a trip.
     */
    val tripSettlements = repository.tripSettlements.map { result ->
        result.getOrElse { emptyList() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Spent per person (sum of split shares).
     * Empty if the active ledger is not a trip.
     */
    val tripSpentByPerson = activeLedger.map { ledger ->
        if (ledger?.type == com.sparkwave.walletatease.core.model.LedgerType.TRIP) {
            repository.tripSpentByPerson().getOrElse { emptyMap() }
        } else {
            emptyMap()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * Paid per person (sum of entries they paid for).
     * Empty if the active ledger is not a trip.
     */
    val tripPaidByPerson = activeLedger.map { ledger ->
        if (ledger?.type == com.sparkwave.walletatease.core.model.LedgerType.TRIP) {
            repository.tripPaidByPerson().getOrElse { emptyMap() }
        } else {
            emptyMap()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * Save a settlement payment.
     */
    fun saveSettlement(settlement: com.sparkwave.walletatease.core.model.trip.Settlement) = change {
        repository.saveSettlement(settlement)
    }

    /**
     * Delete a settlement.
     */
    fun deleteSettlement(id: String) = change {
        repository.deleteSettlement(id)
    }
}

internal sealed interface RescueBackupOutcome {
    object Saving : RescueBackupOutcome
    object Verified : RescueBackupOutcome
    data class Failed(val reason: UiText) : RescueBackupOutcome
}
