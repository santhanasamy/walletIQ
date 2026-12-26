package com.app.walletiq.feature.main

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
import com.app.walletiq.feature.reports.monthlyForecast
import com.app.walletiq.feature.reports.nextRecurringDate
import java.time.LocalDate
import java.time.YearMonth

import androidx.lifecycle.SavedStateHandle
import com.app.walletiq.core.data.LedgerDocuments
import com.app.walletiq.core.data.backup.BackupService
import com.app.walletiq.core.data.backup.RescueOutcome
import com.app.walletiq.core.domain.backup.BackupKind
import com.app.walletiq.core.model.Ledger
import com.app.walletiq.core.model.budgetSpending
import com.app.walletiq.core.model.budgetGroups
import com.app.walletiq.feature.categories.categoryBudgetSpending
import com.app.walletiq.feature.categories.orderedCategories
import java.util.Locale
import java.time.format.DateTimeFormatter

internal data class BudgetComparison(val category: String, val actual: Long, val limit: java.math.BigDecimal)
internal data class Schedule(val rule: RecurringRule, val next: LocalDate?, val postedCount: Int = 0)

internal data class Report(val months: Int, val current: YearMonth, val start: YearMonth,
    val spending: Map<String, Long>, val series: List<Pair<String, Long>>, val income: Long, val expenses: Long,
    val comparisons: List<BudgetComparison>)

internal fun report(ledger: Ledger, current: YearMonth, months: Int): Report {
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

internal data class ScreenData(val ledger: Ledger, val month: YearMonth, val threshold: Int,
    val current: YearMonth, val report: Report, val forecasts: List<MonthlyForecast>) {
    val monthly = ledger.entries.filter { it.date.startsWith(month.toString()) }
    val daily = monthly.groupBy(Entry::date)
    val dayTotals = daily.mapValues { (_, items) -> items.filterNot(Entry::income).sumOf(Entry::cents) }
    fun matches(search: String) = if (search.isBlank()) ledger.entries else ledger.entries.filter {
        it.note.contains(search, true) || it.description.contains(search, true) || it.category.contains(search, true)
    }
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
    private val range = saved.getStateFlow("range", 3)
    private val threshold = MutableStateFlow(80)
    private val notices = Channel<UiText>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()
    private val restore = MutableStateFlow<String?>(null)
    val confirming = restore.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val owner = MutableStateFlow<String?>(null)
    /** Who the pending restore file belongs to, when that is another account. */
    val restoreOwner: StateFlow<String?> = owner.asStateFlow()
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
    val categoryEditorOpen = saved.getStateFlow("categoryEditorOpen", false)
    val day = saved.getStateFlow("day", LocalDate.now().toString())
    val query = saved.getStateFlow("query", "")
    fun search(value: String) { saved["query"] = value }
    fun selectDay(value: LocalDate) { saved["day"] = value.toString() }
    fun navigate(tab: Int, page: Int = 0) {
        saved["page"] = page
        saved["tab"] = tab
        saved["settings"] = false
        saved["categoryEditorOpen"] = false
    }
    fun openSettings(page: Int = 0) {
        saved["settings"] = true
        saved["page"] = page
        saved["categoryEditorOpen"] = false
    }
    fun closeSettings() {
        saved["settings"] = false
        saved["page"] = 0
        saved["categoryEditorOpen"] = false
    }
    fun openCategoryEditor() {
        saved["categoryEditorOpen"] = true
    }
    fun closeCategoryEditor() {
        saved["categoryEditorOpen"] = false
    }
    fun back() {
        if (categoryEditorOpen.value) {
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
            operation().onFailure { notices.send(UiText.Res(R.string.ledger_error_save_changes)) }
        }
    }

    fun delete(id: Long) = change { repository.delete(id) }
    fun toggle(id: Long, active: Boolean) = change { repository.activate(id, active) }
    fun removeRule(id: Long, deletePosted: Boolean = false) = change { repository.deleteRule(id, deletePosted) }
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
            notices.send(if (backups.restore(json).isSuccess) UiText.Res(R.string.ledger_restore_complete) else UiText.Res(R.string.ledger_restore_failed))
        }
    }

    fun fileName(kind: BackupKind): String = backups.fileName(kind)
}
