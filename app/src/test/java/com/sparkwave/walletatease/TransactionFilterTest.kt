package com.sparkwave.walletatease

import androidx.lifecycle.SavedStateHandle
import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.data.backup.ExportScope
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.feature.main.LedgerViewModel
import com.sparkwave.walletatease.feature.transactions.ExportSummary
import com.sparkwave.walletatease.feature.transactions.TxFilter
import com.sparkwave.walletatease.feature.transactions.TxRange
import com.sparkwave.walletatease.feature.transactions.exportScope
import com.sparkwave.walletatease.feature.transactions.exportSummary
import com.sparkwave.walletatease.feature.transactions.filterTransactions
import com.sparkwave.walletatease.feature.transactions.rangeLabel
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Transactions range chips: calendar-month edges, inclusive custom ranges, export scope, summary and label. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionFilterTest {
    private val today = LocalDate.of(2026, 12, 26)
    private val entries = listOf("2026-11-30", "2026-12-01", "2026-12-15", "2026-12-31", "2027-01-01").map {
        Entry(it, 100, "Groceries", "", it, false)
    }

    private fun ids(filter: TxFilter, day: LocalDate = today) = filterTransactions(entries, filter, day).map(Entry::id)

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test fun thisMonthIsWholeCalendarMonth() =
        assertEquals(listOf("2026-12-01", "2026-12-15", "2026-12-31"), ids(TxFilter()))

    @Test fun thisMonthFollowsTodayArgument() =
        assertEquals(listOf("2027-01-01"), ids(TxFilter(), LocalDate.of(2027, 1, 2)))

    @Test fun previousMonthInJanuaryIsDecemberOfLastYear() =
        assertEquals(listOf("2026-12-01", "2026-12-15", "2026-12-31"),
            ids(TxFilter(TxRange.PREVIOUS_MONTH), LocalDate.of(2027, 1, 10)))

    @Test fun customRangeIsInclusiveAndAllowsOneDay() {
        val day = LocalDate.of(2026, 12, 1)
        assertEquals(listOf("2026-12-01"), ids(TxFilter(TxRange.CUSTOM, day, day)))
        assertEquals(listOf("2026-11-30", "2026-12-01", "2026-12-15", "2026-12-31"),
            ids(TxFilter(TxRange.CUSTOM, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 31))))
    }

    @Test fun customWithoutBothDatesIsAllTime() {
        assertEquals(5, ids(TxFilter(TxRange.CUSTOM, LocalDate.of(2026, 12, 1), null)).size)
        assertEquals(ExportScope.All, TxFilter(TxRange.CUSTOM).exportScope(today))
    }

    @Test fun allTimeReturnsEverything() {
        assertEquals(5, ids(TxFilter(TxRange.ALL_TIME)).size)
        assertEquals(ExportScope.All, TxFilter(TxRange.ALL_TIME).exportScope(today))
    }

    @Test fun exportScopeForThisMonth() = assertEquals(
        ExportScope.Range(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)), TxFilter().exportScope(LocalDate.of(2026, 12, 26)))

    @Test fun summaryTotals() {
        val mixed = listOf(
            Entry("a", 1250, "Groceries", "", "2026-12-01", false),
            Entry("b", 240000, "Income", "", "2026-12-02", true),
            Entry("c", 750, "Transport", "", "2026-12-03", false)
        )
        assertEquals(ExportSummary(count = 3, income = 240000, expenses = 2000), exportSummary(mixed))
        assertEquals(ExportSummary(0, 0, 0), exportSummary(emptyList()))
    }

    @Test fun rangeLabelUsAndUk() {
        assertEquals("06/15/2026 – 12/31/2026", rangeLabel(LocalDate.of(2026, 6, 15), LocalDate.of(2026, 12, 31), Locale.US))
        assertEquals("15/06/2026 – 31/12/2026", rangeLabel(LocalDate.of(2026, 6, 15), LocalDate.of(2026, 12, 31), Locale.UK))
    }

    private fun viewModel(activeId: String): LedgerViewModel {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val repository: LedgerRepository = mockk(relaxed = true)
        val personal = LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
        val trip = LedgerInfo("t", LedgerType.TRIP, "Orlando", "✈️", "", "u", emptyList())
        every { repository.ledgers } returns flowOf(Result.success(listOf(personal, trip)))
        every { repository.activeLedgerId } returns MutableStateFlow(activeId)
        val documents: LedgerDocuments = mockk(relaxed = true)
        val backups: BackupService = mockk(relaxed = true)
        return LedgerViewModel(repository, documents, backups, SavedStateHandle())
    }

    @Test fun personalLedgerDefaultsToThisMonth() =
        assertEquals(TxRange.THIS_MONTH, viewModel("p").txFilter.value.range)

    @Test fun tripLedgerDefaultsToAllTime() =
        assertEquals(TxRange.ALL_TIME, viewModel("t").txFilter.value.range)

    @Test fun setTxFilterIsKept() {
        val vm = viewModel("p")
        val custom = TxFilter(TxRange.CUSTOM, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5))
        vm.setTxFilter(custom)
        assertEquals(custom, vm.txFilter.value)
    }

    @Test fun selectLedgerResetsTxFilter() {
        val vm = viewModel("p")
        vm.setTxFilter(TxFilter(TxRange.CUSTOM, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5)))
        vm.selectLedger("p")
        assertEquals(TxFilter(), vm.txFilter.value)
    }
}
