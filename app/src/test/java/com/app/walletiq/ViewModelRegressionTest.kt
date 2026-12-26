package com.app.walletiq

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.app.walletiq.core.data.LedgerDocuments
import com.app.walletiq.core.data.PinStore
import com.app.walletiq.core.data.repository.attempt
import com.app.walletiq.core.data.backup.BackupService
import com.app.walletiq.core.domain.repository.*
import com.app.walletiq.core.model.Ledger
import com.app.walletiq.core.ui.UiText
import com.app.walletiq.feature.authentication.SignInViewModel
import com.app.walletiq.feature.categories.*
import com.app.walletiq.feature.main.LedgerViewModel
import com.app.walletiq.feature.settings.PinChange
import com.app.walletiq.feature.transactioneditor.*
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.After

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelRegressionTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<LedgerRepository>()
    private val entry = Entry(7, 105, "Food", "memo", "2026-12-01", false, "Lunch")

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun centsAreExactAndOverflowIsRejected() {
        assertEquals(105L, parseCents("1.05"))
        assertEquals(Long.MAX_VALUE, parseCents("92233720368547758.07"))
        listOf("", "0", "-1", "1.025", "invalid", "92233720368547758.08").forEach {
            assertNull(it, parseCents(it))
        }
    }

    @Test fun invalidDraftNeverReachesStorage() = runTest {
        val vm = EditorViewModel(repo)
        vm.open(null, false, "2026-02-29", "Food")
        vm.edit(vm.state.value!!.copy(amount = "1.05"))
        vm.save(false)
        runCurrent()
        assertFalse(vm.state.value!!.valid)
        coVerify(exactly = 0) { repo.save(any(), any()) }
    }

    @Test fun duplicateRequiresConfirmationAndSendsOneEvent() = runTest {
        coEvery { repo.save(entry, false) } returns Result.success(SaveResult.PossibleDuplicate)
        coEvery { repo.save(entry, true) } returns Result.success(SaveResult.Saved(7))
        val vm = EditorViewModel(repo)
        vm.events.test {
            vm.open(entry, false, null, "Food")
            vm.save(false)
            vm.save(false)
            runCurrent()
            assertTrue(vm.state.value!!.duplicate)
            expectNoEvents()
            vm.save(false, confirm = true)
            runCurrent()
            assertEquals(UiText.Res(R.string.editor_transaction_saved), awaitItem())
            assertNull(vm.state.value)
            expectNoEvents()
        }
        coVerify(exactly = 1) { repo.save(entry, false) }
        coVerify(exactly = 1) { repo.save(entry, true) }
    }

    @Test fun discardingNewDuplicateDoesNotDeleteOriginal() = runTest {
        coEvery { repo.save(any(), false) } returns Result.success(SaveResult.PossibleDuplicate)
        val vm = EditorViewModel(repo)
        vm.open(null, false, entry.date, "Food")
        vm.edit(vm.state.value!!.copy(amount = "1.05"))
        vm.save(false)
        runCurrent()
        vm.discardDuplicate()
        runCurrent()
        assertNull(vm.state.value)
        coVerify(exactly = 0) { repo.delete(any()) }
    }

    @Test fun failedSaveKeepsDraftForRetry() = runTest {
        coEvery { repo.save(entry, false) } returns Result.failure(IllegalStateException())
        val vm = EditorViewModel(repo)
        vm.open(entry, false, null, "Food")
        vm.save(false)
        runCurrent()
        val draft = requireNotNull(vm.state.value)
        assertEquals("Lunch", draft.description)
        assertNotNull(draft.error)
        assertTrue(draft.valid)
    }

    @Test fun saveAnotherKeepsCategoryAndDateOnly() = runTest {
        coEvery { repo.save(any(), false) } returns Result.success(SaveResult.Saved(9))
        val vm = EditorViewModel(repo)
        vm.open(null, false, entry.date, "Food")
        vm.edit(vm.state.value!!.copy(amount = "3", note = "memo", description = "Lunch"))
        vm.save(true)
        runCurrent()
        val next = requireNotNull(vm.state.value)
        assertEquals("Food", next.category)
        assertEquals(entry.date, next.date)
        assertEquals("", next.amount + next.note + next.description)
        assertNull(next.id)
    }

    @Test fun endBeforeStartBlocksRecurringSave() = runTest {
        val plans = PlanViewModel(repo)
        plans.open("Food", false)
        plans.edit(plans.state.value!!.copy(amount = "8", date = "2026-01-02", endDate = "2026-01-01"))
        plans.save()
        runCurrent()
        assertFalse(plans.state.value!!.valid)
        coVerify(exactly = 0) { repo.saveRule(any()) }
    }

    @Test fun budgetSaveUsesIntegerCents() = runTest {
        every { repo.ledger } returns flowOf(Result.success(Ledger(emptyList(), emptyMap(), emptyList(), emptyList(), listOf("Food"), emptyMap(), emptySet())))
        coEvery { repo.budget("Food", 1250L) } returns Result.success(Unit)
        val plans = PlanViewModel(repo)
        plans.open("Food")
        plans.edit(plans.state.value!!.copy(amount = "12.50"))
        plans.save()
        runCurrent()
        assertNull(plans.state.value)
        coVerify(exactly = 1) { repo.budget("Food", 1250L) }
    }

    @Test fun childBudgetOverParentShowsWarning() = runTest {
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")
        val budgets = mapOf("Eat Out" to 30000L, "Eat Out › Dinner" to 15000L)
        every { repo.ledger } returns flowOf(Result.success(Ledger(emptyList(), budgets, emptyList(), emptyList(), categories, emptyMap(), emptySet())))
        coEvery { repo.budget("Eat Out › Lunch", 50000L) } returns Result.success(Unit)
        val plans = PlanViewModel(repo)
        plans.openBudget("Eat Out › Lunch", null)
        plans.edit(plans.state.value!!.copy(amount = "500.00"))
        plans.save()
        runCurrent()
        // Should show warning (allocated would be 65000, parent budget is 30000)
        assertNotNull(plans.state.value?.overAllocationWarning)
        assertEquals("Eat Out", plans.state.value?.overAllocationWarning?.parentCategory)
        assertEquals(30000L, plans.state.value?.overAllocationWarning?.parentBudget)
        assertEquals(65000L, plans.state.value?.overAllocationWarning?.allocated)
        assertEquals(35000L, plans.state.value?.overAllocationWarning?.overBy)
        coVerify(exactly = 0) { repo.budget(any(), any()) }
    }

    @Test fun parentBudgetBelowAllocatedShowsWarning() = runTest {
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")
        val budgets = mapOf("Eat Out" to 50000L, "Eat Out › Lunch" to 20000L, "Eat Out › Dinner" to 15000L)
        every { repo.ledger } returns flowOf(Result.success(Ledger(emptyList(), budgets, emptyList(), emptyList(), categories, emptyMap(), emptySet())))
        coEvery { repo.budget("Eat Out", 30000L) } returns Result.success(Unit)
        val plans = PlanViewModel(repo)
        plans.openBudget("Eat Out", 50000L)
        plans.edit(plans.state.value!!.copy(amount = "300.00"))
        plans.save()
        runCurrent()
        // Should show warning (new parent 30000, allocated 35000)
        assertNotNull(plans.state.value?.overAllocationWarning)
        assertEquals("Eat Out", plans.state.value?.overAllocationWarning?.parentCategory)
        assertEquals(30000L, plans.state.value?.overAllocationWarning?.parentBudget)
        assertEquals(35000L, plans.state.value?.overAllocationWarning?.allocated)
        assertEquals(5000L, plans.state.value?.overAllocationWarning?.overBy)
        coVerify(exactly = 0) { repo.budget(any(), any()) }
    }

    @Test fun reducingOverAllocationSavesDirectly() = runTest {
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")
        val budgets = mapOf("Eat Out" to 30000L, "Eat Out › Lunch" to 20000L, "Eat Out › Dinner" to 20000L)
        every { repo.ledger } returns flowOf(Result.success(Ledger(emptyList(), budgets, emptyList(), emptyList(), categories, emptyMap(), emptySet())))
        coEvery { repo.budget("Eat Out › Lunch", 15000L) } returns Result.success(Unit)
        val plans = PlanViewModel(repo)
        plans.openBudget("Eat Out › Lunch", 20000L)
        plans.edit(plans.state.value!!.copy(amount = "150.00"))
        plans.save()
        runCurrent()
        // Should NOT show warning (reducing over-allocation from 10000 to 5000)
        assertNull(plans.state.value?.overAllocationWarning)
        assertNull(plans.state.value) // Dialog closed after save
        coVerify(exactly = 1) { repo.budget("Eat Out › Lunch", 15000L) }
    }

    @Test fun confirmSavePersistsAfterWarning() = runTest {
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")
        val budgets = mapOf("Eat Out" to 30000L, "Eat Out › Dinner" to 15000L)
        every { repo.ledger } returns flowOf(Result.success(Ledger(emptyList(), budgets, emptyList(), emptyList(), categories, emptyMap(), emptySet())))
        coEvery { repo.budget("Eat Out › Lunch", 50000L) } returns Result.success(Unit)
        val plans = PlanViewModel(repo)
        plans.openBudget("Eat Out › Lunch", null)
        plans.edit(plans.state.value!!.copy(amount = "500.00"))
        plans.save()
        runCurrent()
        assertNotNull(plans.state.value?.overAllocationWarning)
        plans.confirmSave()
        runCurrent()
        assertNull(plans.state.value) // Dialog closed after save
        coVerify(exactly = 1) { repo.budget("Eat Out › Lunch", 50000L) }
    }

    @Test fun cancelWarningKeepsDialog() = runTest {
        val categories = listOf("Eat Out › Lunch", "Eat Out › Dinner")
        val budgets = mapOf("Eat Out" to 30000L, "Eat Out › Dinner" to 15000L)
        every { repo.ledger } returns flowOf(Result.success(Ledger(emptyList(), budgets, emptyList(), emptyList(), categories, emptyMap(), emptySet())))
        val plans = PlanViewModel(repo)
        plans.openBudget("Eat Out › Lunch", null)
        plans.edit(plans.state.value!!.copy(amount = "500.00"))
        plans.save()
        runCurrent()
        assertNotNull(plans.state.value?.overAllocationWarning)
        plans.cancelOverAllocation()
        // Should clear warning but keep dialog with amount
        assertNull(plans.state.value?.overAllocationWarning)
        assertNotNull(plans.state.value)
        assertEquals("500.00", plans.state.value?.amount)
        coVerify(exactly = 0) { repo.budget(any(), any()) }
    }

    @Test fun childNeedsParentAndUniqueName() {
        val child = CategoryDraft(CategoryTarget.Plan, null, true, "Food", "Electric")
        val existing = listOf("Utilities", "Utilities › Electric")
        assertFalse(child.valid(existing))
        assertFalse(child.copy(parent = "Utilities", input = "electric").valid(existing))
        assertTrue(child.copy(parent = "Utilities", input = "New Sub").valid(existing))
    }

    @Test fun settingsNavigationAndBack() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val vm = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), SavedStateHandle())
        vm.navigate(2)
        vm.openSettings(3)
        assertTrue(vm.settingsOpen.value)
        assertEquals(3, vm.page.value)
        vm.back()
        assertTrue(vm.settingsOpen.value)
        assertEquals(0, vm.page.value)
        vm.back()
        assertFalse(vm.settingsOpen.value)
        assertEquals(2, vm.tab.value)
    }

    @Test fun settingsBackFromMainPage() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val vm = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), SavedStateHandle())
        vm.openSettings()
        assertTrue(vm.settingsOpen.value)
        vm.back()
        assertFalse(vm.settingsOpen.value)
    }

    @Test fun navigateToTabClosesSettings() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val vm = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), SavedStateHandle())
        vm.openSettings()
        assertTrue(vm.settingsOpen.value)
        vm.navigate(4)
        assertFalse(vm.settingsOpen.value)
        assertEquals(4, vm.tab.value)
    }

    @Test fun settingsStateRestoration() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val handle = SavedStateHandle()
        val vm = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), handle)
        vm.openSettings(2)
        vm.navigate(3)
        vm.search("rent")
        val restored = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), handle)
        assertFalse(restored.settingsOpen.value)
        assertEquals(0, restored.page.value)
        assertEquals(3, restored.tab.value)
        assertEquals("rent", restored.query.value)
    }

    @Test fun backFromNonHomeTab() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val vm = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), SavedStateHandle())
        vm.navigate(2)
        assertEquals(2, vm.tab.value)
        vm.back()
        assertEquals(0, vm.tab.value)
    }

    @Test fun settingsOpenStateRestoration() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val handle = SavedStateHandle()
        val vm = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), handle)
        vm.navigate(3)
        vm.openSettings(2)
        val restored = LedgerViewModel(repo, mockk<LedgerDocuments>(), mockk<BackupService>(relaxed = true), handle)
        assertTrue(restored.settingsOpen.value)
        assertEquals(2, restored.page.value)
        assertEquals(3, restored.tab.value)
    }

    @Test fun readOfForeignBackupExposesOwner() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val documents = mockk<LedgerDocuments>()
        val backups = mockk<BackupService>(relaxed = true)
        coEvery { documents.read("content://b") } returns Result.success("{}")
        coEvery { backups.foreignOwner("{}") } returns "jo•••@gmail.com"
        val vm = LedgerViewModel(repo, documents, backups, SavedStateHandle())
        vm.read("content://b")
        advanceUntilIdle()
        assertEquals("jo•••@gmail.com", vm.restoreOwner.value)
        vm.confirmRestore(false)
        assertNull(vm.restoreOwner.value)
    }

    @Test fun mismatchedPinCannotConfigureLock() {
        val pins = mockk<PinStore>()
        every { pins.configured() } returns false
        val lock = SignInViewModel(pins, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), dispatcher)
        lock.enter("1234")
        lock.confirm("4321")
        lock.checkPin()
        assertFalse(lock.state.value.unlocked)
        assertTrue(lock.state.value.message != null)
        verify(exactly = 0) { pins.set(any()) }
        assertFalse(PinChange(true, "1234", "9876", "6789").canSave)
    }

    @Test fun repositoryErrorsAreReportedAndCancellationPropagates() = runTest {
        assertTrue(attempt<Unit> { error("disk full") }.isFailure)
        try {
            attempt<Unit> { throw CancellationException("stop") }
            fail("Cancellation must propagate")
        } catch (expected: CancellationException) {
            assertEquals("stop", expected.message)
        }
    }

    @Test fun openBudgetPrefillsAmount() = runTest {
        val plans = PlanViewModel(repo)
        plans.openBudget("Groceries", 45000L)
        val draft = requireNotNull(plans.state.value)
        assertEquals("450.00", draft.amount)
        assertEquals(45000L, draft.existing)
        assertEquals("Groceries", draft.category)
        assertNull(draft.income)
    }

    @Test fun removeBudgetCallsRepositoryAndCloses() = runTest {
        coEvery { repo.removeBudget("Groceries") } returns Result.success(Unit)
        val plans = PlanViewModel(repo)
        plans.openBudget("Groceries", 45000L)
        plans.removeBudget()
        runCurrent()
        assertNull(plans.state.value)
        coVerify(exactly = 1) { repo.removeBudget("Groceries") }
    }

    @Test fun removeBudgetFailureShowsError() = runTest {
        coEvery { repo.removeBudget("Groceries") } returns Result.failure(IllegalStateException())
        val plans = PlanViewModel(repo)
        plans.openBudget("Groceries", 45000L)
        plans.removeBudget()
        runCurrent()
        val draft = requireNotNull(plans.state.value)
        assertEquals(UiText.Res(R.string.plan_error_save_failed), draft.error)
    }

    @Test fun zeroBudgetIsInvalidAndRemoveIsSeparate() = runTest {
        val plans = PlanViewModel(repo)
        plans.openBudget("Groceries", 45000L)
        plans.edit(plans.state.value!!.copy(amount = "0"))
        assertFalse(plans.state.value!!.valid)
        plans.save()
        runCurrent()
        coVerify(exactly = 0) { repo.budget(any(), any()) }
        coVerify(exactly = 0) { repo.removeBudget(any()) }
    }

    @Test fun reportBudgetComparisonUsesRemappedSpending() {
        val ledger = Ledger(
            entries = listOf(Entry(1, 500, "Utilities", "note", "2026-12-15", false, "")),
            budgets = mapOf("Utilities › Other" to 1000),
            rules = emptyList(),
            occurrences = emptyList(),
            categories = listOf("Utilities", "Utilities › Electric", "Utilities › Other"),
            icons = emptyMap()
        )
        val report = com.app.walletiq.feature.main.report(ledger, java.time.YearMonth.of(2026, 12), 1)
        // Parent-level rollup: direct parent spending remapped to "Other" is included in "Utilities" aggregate
        val utilitiesComparison = report.comparisons.find { it.category == "Utilities" }
        assertNotNull(utilitiesComparison)
        assertEquals(500L, utilitiesComparison!!.actual)
    }
}
