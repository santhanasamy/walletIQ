package com.sparkwave.walletatease

import androidx.lifecycle.SavedStateHandle
import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.feature.ledgers.isLedgerOwner
import com.sparkwave.walletatease.feature.ledgers.resolveDetailsLedger
import com.sparkwave.walletatease.feature.ledgers.shouldCloseDetails
import com.sparkwave.walletatease.feature.main.LedgerViewModel
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Ledger Details navigation: opening details never switches the active ledger; back and tabs close it. */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerNavigationTest {
    private lateinit var repository: LedgerRepository
    private lateinit var vm: LedgerViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = mockk(relaxed = true)
        every { repository.ledgers } returns flowOf(Result.success(emptyList()))
        every { repository.activeLedgerId } returns MutableStateFlow("p")
        val documents: LedgerDocuments = mockk(relaxed = true)
        val backups: BackupService = mockk(relaxed = true)
        vm = LedgerViewModel(repository, documents, backups, SavedStateHandle())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun openDetailsSetsIdWithoutSwitchingLedger() {
        vm.openLedgerDetails("s")
        assertEquals("s", vm.ledgerDetailsId.value)
        coVerify(exactly = 0) { repository.selectLedger(any()) }
    }

    @Test
    fun backClosesDetailsFirst() {
        vm.navigate(2)
        vm.openLedgerDetails("s")
        vm.back()
        assertNull(vm.ledgerDetailsId.value)
        assertEquals(2, vm.tab.value)
    }

    @Test
    fun navigateClearsDetails() {
        vm.openLedgerDetails("s")
        vm.navigate(1)
        assertNull(vm.ledgerDetailsId.value)
    }

    @Test
    fun closeDetailsClearsId() {
        vm.openLedgerDetails("s")
        vm.closeLedgerDetails()
        assertNull(vm.ledgerDetailsId.value)
    }

    @Test
    fun detailsLedgerResolvesToNullWhenGone() {
        val s = LedgerInfo("s", LedgerType.SHARED, "Household", "🏠", "", "u", emptyList())
        assertEquals(s, resolveDetailsLedger("s", listOf(s)))
        assertNull(resolveDetailsLedger("s", emptyList()))
        assertNull(resolveDetailsLedger(null, listOf(s)))
    }

    @Test
    fun tripNeverResolvesToLedgerDetails() {
        val t = LedgerInfo("t", LedgerType.TRIP, "Orlando", "✈️", "", "u", emptyList())
        assertNull(resolveDetailsLedger("t", listOf(t)))
    }

    @Test
    fun detailsStayOpenUntilLedgersLoad() {
        val s = LedgerInfo("s", LedgerType.SHARED, "Household", "🏠", "", "u", emptyList())
        // Before the first emission the list is empty; that must not close a restored page.
        assertFalse(shouldCloseDetails("s", emptyList(), loaded = false))
        assertTrue(shouldCloseDetails("s", emptyList(), loaded = true))
        assertFalse(shouldCloseDetails("s", listOf(s), loaded = true))
        assertFalse(shouldCloseDetails(null, emptyList(), loaded = true))
    }

    @Test
    fun ledgersLoadedFlipsOnFirstEmission() = kotlinx.coroutines.test.runTest {
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { vm.ledgersLoaded.collect {} }
        assertTrue(vm.ledgersLoaded.value)
        job.cancel()
    }

    @Test
    fun activeLedgerIdComesFromRepository() = assertEquals("p", vm.activeLedgerId.value)

    @Test
    fun blankOwnerCountsAsOwner() =
        assertTrue(isLedgerOwner(LedgerInfo("p", LedgerType.PERSONAL, "P", "👤", "", "", emptyList()), "u"))

    @Test
    fun ownerMatchesUidOnly() {
        val s = LedgerInfo("s", LedgerType.SHARED, "Household", "🏠", "", "u", emptyList())
        assertTrue(isLedgerOwner(s, "u"))
        assertFalse(isLedgerOwner(s, "someone-else"))
    }
}
