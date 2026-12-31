package com.sparkwave.walletatease

import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.categories.CategoryViewModel
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryViewModelSheetTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: LedgerRepository
    private lateinit var documents: LedgerDocuments
    private lateinit var vm: CategoryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = mockk(relaxed = true)
        documents = mockk(relaxed = true)
        vm = CategoryViewModel(repository, documents)
        coEvery { repository.saveCategory(any(), any(), any()) } returns Result.success(Unit)
        coEvery { repository.setCategoryIcon(any(), any()) } returns Result.success(Unit)
        coEvery { documents.rename(any(), any()) } returns Result.success(Unit)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun saveFromSheet_newTopLevelCategory_callsSaveCategory() = runTest {
        val categories = listOf("Groceries", "Housing")
        val error = vm.saveFromSheet(null, null, "CustomCat", "tag", categories)
        advanceUntilIdle()

        assertNull(error)
        coVerify { repository.saveCategory(null, "CustomCat", "tag") }
        coVerify(exactly = 0) { repository.setCategoryIcon(any(), any()) }
    }

    @Test
    fun saveFromSheet_newSubcategory_callsSaveCategoryWithFullName() = runTest {
        val categories = listOf("Groceries", "Housing")
        val error = vm.saveFromSheet(null, "Groceries", "Frozen", "snowflake", categories)
        advanceUntilIdle()

        assertNull(error)
        coVerify { repository.saveCategory(null, "Groceries › Frozen", "snowflake") }
        coVerify(exactly = 0) { documents.rename(any(), any()) }
    }

    @Test
    fun saveFromSheet_renameCategory_callsSaveCategoryAndRename() = runTest {
        val categories = listOf("OldName", "Housing")
        val error = vm.saveFromSheet("OldName", null, "NewName", "tag", categories)
        advanceUntilIdle()

        assertNull(error)
        coVerify { repository.saveCategory("OldName", "NewName", "tag") }
        coVerify { documents.rename("OldName", "NewName") }
    }

    @Test
    fun saveFromSheet_unchangedName_noSaveCall() = runTest {
        val categories = listOf("Groceries", "Housing")
        val error = vm.saveFromSheet("Groceries", null, "Groceries", "shopping-cart", categories)
        advanceUntilIdle()

        assertNull(error)
        coVerify(exactly = 0) { repository.saveCategory(any(), any(), any()) }
        // Icon-only change
        coVerify { repository.setCategoryIcon("Groceries", "shopping-cart") }
    }

    @Test
    fun saveFromSheet_emptyLeafName_returnsError() = runTest {
        val categories = listOf("Groceries")
        val error = vm.saveFromSheet(null, null, "", "tag", categories)
        advanceUntilIdle()

        assertNotNull(error)
        assertEquals(UiText.Res(R.string.category_error_empty_name), error)
        coVerify(exactly = 0) { repository.saveCategory(any(), any(), any()) }
    }

    @Test
    fun saveFromSheet_leafWithSeparator_returnsError() = runTest {
        val categories = listOf("Groceries")
        val error = vm.saveFromSheet(null, null, "Bad › Name", "tag", categories)
        advanceUntilIdle()

        assertNotNull(error)
        assertEquals(UiText.Res(R.string.category_error_invalid_name), error)
        coVerify(exactly = 0) { repository.saveCategory(any(), any(), any()) }
    }

    @Test
    fun saveFromSheet_duplicateName_returnsError() = runTest {
        val categories = listOf("Groceries", "Housing")
        val error = vm.saveFromSheet(null, null, "Groceries", "tag", categories)
        advanceUntilIdle()

        assertNotNull(error)
        assertEquals(UiText.Res(R.string.category_error_duplicate), error)
        coVerify(exactly = 0) { repository.saveCategory(any(), any(), any()) }
    }

    @Test
    fun saveFromSheet_repositoryFailure_returnsError() = runTest {
        coEvery { repository.saveCategory(any(), any(), any()) } returns Result.failure(Exception("DB error"))
        val categories = listOf("Groceries")
        val error = vm.saveFromSheet(null, null, "NewCat", "tag", categories)
        advanceUntilIdle()

        assertNotNull(error)
        assertEquals(UiText.Res(R.string.category_error_save), error)
    }

    @Test
    fun changeIconFromSheet_validIcon_callsSetCategoryIcon() = runTest {
        val error = vm.changeIconFromSheet("Groceries", "shopping-cart")
        advanceUntilIdle()

        assertNull(error)
        coVerify { repository.setCategoryIcon("Groceries", "shopping-cart") }
    }

    @Test
    fun changeIconFromSheet_repositoryFailure_returnsError() = runTest {
        coEvery { repository.setCategoryIcon(any(), any()) } returns Result.failure(Exception("DB error"))
        val error = vm.changeIconFromSheet("Groceries", "shopping-cart")
        advanceUntilIdle()

        assertNotNull(error)
        assertEquals(UiText.Res(R.string.category_error_save), error)
    }
}
