package com.sparkwave.walletatease

import androidx.lifecycle.SavedStateHandle
import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.data.ReadOnlyLedgerException
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.main.LedgerViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** LedgerViewModel's read-only handling: canEdit follows the repository, and a viewer write shows the read-only message. */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModelReadOnlyTest {
    private lateinit var repository: LedgerRepository
    private val readOnly = MutableStateFlow(false)
    private lateinit var vm: LedgerViewModel
    private lateinit var documents: LedgerDocuments
    private lateinit var backups: BackupService

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = mockk(relaxed = true)
        every { repository.ledgers } returns flowOf(Result.success(emptyList()))
        every { repository.activeLedgerId } returns MutableStateFlow("s")
        every { repository.activeLedgerReadOnly } returns readOnly
        documents = mockk(relaxed = true)
        backups = mockk(relaxed = true)
        vm = LedgerViewModel(repository, documents, backups, SavedStateHandle())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun canEditFollowsTheActiveLedgerRole() = runTest {
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { vm.canEdit.collect {} }
        assertTrue(vm.canEdit.value)
        readOnly.value = true
        assertFalse(vm.canEdit.value)
        readOnly.value = false
        assertTrue(vm.canEdit.value)
        job.cancel()
    }

    @Test
    fun readOnlyFailureShowsReadOnlyMessage() = runTest {
        coEvery { repository.delete(any()) } returns Result.failure(ReadOnlyLedgerException())
        vm.delete("e1")
        assertEquals(UiText.Res(R.string.ledger_error_read_only), vm.messages.first())
    }

    @Test
    fun readOnlyRestoreShowsReadOnlyMessage() = runTest {
        coEvery { documents.read(any()) } returns Result.success("{}")
        coEvery { backups.restore(any()) } returns Result.failure(ReadOnlyLedgerException())
        vm.read("content://backup")
        vm.confirmRestore(true)
        assertEquals(UiText.Res(R.string.ledger_error_read_only), vm.messages.first())
    }

    @Test
    fun otherRestoreFailureKeepsTheRestoreFailedMessage() = runTest {
        coEvery { documents.read(any()) } returns Result.success("{}")
        coEvery { backups.restore(any()) } returns Result.failure(IllegalArgumentException("Unsupported backup"))
        vm.read("content://backup")
        vm.confirmRestore(true)
        assertEquals(UiText.Res(R.string.ledger_restore_failed), vm.messages.first())
    }

    @Test
    fun otherFailureKeepsTheGenericMessage() = runTest {
        coEvery { repository.delete(any()) } returns Result.failure(IllegalStateException("disk"))
        vm.delete("e1")
        assertEquals(UiText.Res(R.string.ledger_error_save_changes), vm.messages.first())
    }
}
