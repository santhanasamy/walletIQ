package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.PinStore
import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.data.account.AccountDataEraser
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.feature.reminders.ReminderRepository
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDataEraserTest {
    private val ledger: LedgerRepository = mockk()
    private val settings: SettingsRepository = mockk(relaxed = true)
    private val places: ReminderRepository = mockk(relaxed = true)
    private val pins: PinStore = mockk(relaxed = true)
    private val binding: AccountBindingStore = mockk(relaxed = true)

    @Test
    fun eraseRunsInOrderAndClearsMarkerLast() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val eraser = AccountDataEraser(ledger, settings, places, pins, binding, io)
        coEvery { ledger.eraseAll() } returns Result.success(Unit)

        assertTrue(eraser.erase().isSuccess)

        verifyOrder {
            binding.markWipePending()
            settings.resetFinance()
            places.removeAll()
            pins.clear()
            binding.unbind()
            binding.clearWipePending()
        }
        coVerify(exactly = 1) { ledger.eraseAll() }
    }

    @Test
    fun failureMidWipeKeepsMarkerAndRetryFinishes() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val eraser = AccountDataEraser(ledger, settings, places, pins, binding, io)
        coEvery { ledger.eraseAll() } returns Result.failure(IllegalStateException("disk")) andThen Result.success(Unit)

        assertTrue(eraser.erase().isFailure)
        verify(exactly = 1) { binding.markWipePending() }
        verify(exactly = 0) { settings.resetFinance() }
        verify(exactly = 0) { pins.clear() }
        verify(exactly = 0) { binding.unbind() }
        verify(exactly = 0) { binding.clearWipePending() }

        assertTrue(eraser.erase().isSuccess)
        verify(exactly = 1) { binding.unbind() }
        verify(exactly = 1) { binding.clearWipePending() }
    }

    @Test
    fun neverTouchesAppearance() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val eraser = AccountDataEraser(ledger, settings, places, pins, binding, io)
        coEvery { ledger.eraseAll() } returns Result.success(Unit)

        eraser.erase()

        verify(exactly = 0) { settings.update(any()) }
    }

    @Test
    fun pendingReturnsTrueWhenWipePending() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val eraser = AccountDataEraser(ledger, settings, places, pins, binding, io)
        every { binding.wipePending() } returns true
        assertTrue(eraser.pending())
    }

    @Test
    fun pendingReturnsFalseWhenNoWipePending() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val eraser = AccountDataEraser(ledger, settings, places, pins, binding, io)
        every { binding.wipePending() } returns false
        assertFalse(eraser.pending())
    }
}
