package com.app.walletiq

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.app.walletiq.core.data.LedgerDocuments
import com.app.walletiq.core.data.PinStore
import com.app.walletiq.core.data.repository.attempt
import com.app.walletiq.core.domain.repository.*
import com.app.walletiq.core.model.Ledger
import com.app.walletiq.feature.authentication.LockViewModel
import com.app.walletiq.feature.categories.*
import com.app.walletiq.feature.home.LedgerViewModel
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
            assertEquals("Transaction saved", awaitItem())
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
        coEvery { repo.budget("Food", 1250L) } returns Result.success(Unit)
        val plans = PlanViewModel(repo)
        plans.open("Food")
        plans.edit(plans.state.value!!.copy(amount = "12.50"))
        plans.save()
        runCurrent()
        assertNull(plans.state.value)
        coVerify(exactly = 1) { repo.budget("Food", 1250L) }
    }

    @Test fun childNeedsParentAndUniqueName() {
        val child = CategoryDraft(CategoryTarget.Plan, null, true, "Food", "Gas")
        val existing = listOf("Utilities", "Utilities â€º Gas")
        assertFalse(child.valid(existing))
        assertFalse(child.copy(parent = "Utilities", input = "gas").valid(existing))
        assertTrue(child.copy(parent = "Utilities", input = "Mobile").valid(existing))
    }

    @Test fun navigationBackAndRestoration() = runTest {
        every { repo.ledger } returns emptyFlow<Result<Ledger>>()
        val handle = SavedStateHandle()
        val vm = LedgerViewModel(repo, mockk<LedgerDocuments>(), handle)
        vm.navigate(4, 1)
        vm.search("rent")
        val restored = LedgerViewModel(repo, mockk<LedgerDocuments>(), handle)
        assertEquals(1, restored.page.value)
        assertEquals("rent", restored.query.value)
        restored.back()
        assertEquals(4, restored.tab.value)
        assertEquals(0, restored.page.value)
        restored.back()
        assertEquals(0, restored.tab.value)
    }

    @Test fun mismatchedPinCannotConfigureLock() {
        val pins = mockk<PinStore>()
        every { pins.configured() } returns false
        val lock = LockViewModel(pins)
        lock.enter("1234")
        lock.confirm("4321")
        lock.checkPin()
        assertFalse(lock.state.value.unlocked)
        assertTrue(lock.state.value.message.isNotBlank())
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
}
