package com.app.walletiq

import app.cash.turbine.test
import com.app.walletiq.core.domain.repository.LedgerRepository
import com.app.walletiq.core.domain.repository.SaveResult
import com.app.walletiq.core.model.categoryCatalog
import com.app.walletiq.feature.transactioneditor.Draft
import com.app.walletiq.feature.transactioneditor.EditorViewModel
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelIncomeTypeTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: LedgerRepository
    private lateinit var vm: EditorViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = mockk(relaxed = true)
        vm = EditorViewModel(repository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun newIncomeDraftDefaultsToFirstIncomeType() = runTest {
        vm.open(item = null, income = true, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft = vm.state.value
        assertNotNull(draft)
        assertTrue(draft!!.income)
        val expectedIncomeType = categoryCatalog.incomeTypes.firstOrNull() ?: "Income"
        assertEquals(expectedIncomeType, draft.category)
        assertEquals(expectedIncomeType, draft.incomeType)
        assertEquals("Groceries", draft.expenseCategory)
    }

    @Test
    fun newExpenseDraftUsesProvidedCategory() = runTest {
        vm.open(item = null, income = false, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft = vm.state.value
        assertNotNull(draft)
        assertFalse(draft!!.income)
        assertEquals("Groceries", draft.category)
        assertEquals("Groceries", draft.expenseCategory)
        assertEquals("", draft.incomeType)
    }

    @Test
    fun editingIncomeEntryPreservesIncomeType() = runTest {
        val entry = Entry(1L, 240000, "Salary", "Paycheck", LocalDate.now().toString(), true, "")
        vm.open(item = entry, income = true, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft = vm.state.value
        assertNotNull(draft)
        assertTrue(draft!!.income)
        assertEquals("Salary", draft.category)
        assertEquals("Salary", draft.incomeType)
        assertEquals("Groceries", draft.expenseCategory)
    }

    @Test
    fun editingExpenseEntryPreservesExpenseCategory() = runTest {
        val entry = Entry(2L, 12500, "Groceries", "Weekly", LocalDate.now().toString(), false, "")
        vm.open(item = entry, income = false, date = null, category = "Transport")
        advanceUntilIdle()

        val draft = vm.state.value
        assertNotNull(draft)
        assertFalse(draft!!.income)
        assertEquals("Groceries", draft.category)
        assertEquals("Groceries", draft.expenseCategory)
        assertEquals("", draft.incomeType)
    }

    @Test
    fun switchingFromExpenseToIncomeDefaultsToFirstIncomeType() = runTest {
        vm.open(item = null, income = false, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft1 = vm.state.value!!
        vm.edit(draft1.copy(income = true, category = "Salary", incomeType = "Salary"))
        advanceUntilIdle()

        val draft2 = vm.state.value
        assertNotNull(draft2)
        assertTrue(draft2!!.income)
        assertEquals("Salary", draft2.category)
        assertEquals("Groceries", draft2.expenseCategory)
        assertEquals("Salary", draft2.incomeType)
    }

    @Test
    fun switchingFromIncomeToExpensePreservesIncomeTypeInState() = runTest {
        vm.open(item = null, income = true, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft1 = vm.state.value!!
        vm.edit(draft1.copy(income = true, category = "Salary", incomeType = "Salary"))
        advanceUntilIdle()

        val draft2 = vm.state.value!!
        vm.edit(draft2.copy(income = false, category = "Groceries", expenseCategory = "Groceries"))
        advanceUntilIdle()

        val draft3 = vm.state.value
        assertNotNull(draft3)
        assertFalse(draft3!!.income)
        assertEquals("Groceries", draft3.category)
        assertEquals("Groceries", draft3.expenseCategory)
        assertEquals("Salary", draft3.incomeType)
    }

    @Test
    fun savingIncomeSavesSelectedIncomeType() = runTest {
        coEvery { repository.save(any(), any()) } returns Result.success(SaveResult.Saved(1L))

        vm.open(item = null, income = true, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft = vm.state.value!!
        vm.edit(draft.copy(amount = "2400.00", category = "Salary", incomeType = "Salary", date = LocalDate.now().toString()))
        advanceUntilIdle()

        vm.save(another = false)
        advanceUntilIdle()

        coVerify {
            repository.save(match {
                it.income && it.category == "Salary" && it.cents == 240000L
            }, any())
        }
    }

    @Test
    fun savingExpenseSavesSelectedExpenseCategory() = runTest {
        coEvery { repository.save(any(), any()) } returns Result.success(SaveResult.Saved(1L))

        vm.open(item = null, income = false, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft = vm.state.value!!
        vm.edit(draft.copy(amount = "125.50", category = "Eat Out", expenseCategory = "Eat Out", date = LocalDate.now().toString()))
        advanceUntilIdle()

        vm.save(another = false)
        advanceUntilIdle()

        coVerify {
            repository.save(match {
                !it.income && it.category == "Eat Out" && it.cents == 12550L
            }, any())
        }
    }

    @Test
    fun oldIncomeEntryWithBlankCategoryStillValid() = runTest {
        val entry = Entry(3L, 150000, "", "Old income", LocalDate.now().toString(), true, "")
        vm.open(item = entry, income = true, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft = vm.state.value
        assertNotNull(draft)
        assertTrue(draft!!.income)
        assertEquals("", draft.category)
        // Valid should be true because income entries don't require a category
        assertTrue(draft.valid)
    }

    @Test
    fun legacyIncomeEntryPreservesGenericIncomeCategory() = runTest {
        val entry = Entry(4L, 100000, "Income", "Legacy entry", LocalDate.now().toString(), true, "")
        vm.open(item = entry, income = true, date = null, category = "Groceries")
        advanceUntilIdle()

        val draft = vm.state.value
        assertNotNull(draft)
        assertTrue(draft!!.income)
        assertEquals("Income", draft.category)
        assertEquals("Income", draft.incomeType)
        assertEquals("Groceries", draft.expenseCategory)
    }
}
