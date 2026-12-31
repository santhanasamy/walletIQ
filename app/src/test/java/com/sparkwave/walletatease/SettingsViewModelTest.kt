package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.PinStore
import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.domain.repository.ChartPreferences
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.settings.PinChange
import com.sparkwave.walletatease.feature.settings.SettingsViewModel
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var settings: SettingsRepository
    private lateinit var charts: ChartPreferences
    private lateinit var pins: PinStore
    private lateinit var syncController: com.sparkwave.walletatease.core.sync.SyncController
    private lateinit var vm: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(android.util.Log::class)
        every { android.util.Log.w(any(), any<String>()) } returns 0
        every { android.util.Log.e(any(), any(), any()) } returns 0
        settings = mockk<SettingsRepository>(relaxed = true)
        charts = mockk<ChartPreferences>(relaxed = true)
        pins = mockk(relaxed = false)
        syncController = mockk(relaxed = false)
        every { syncController.status } returns kotlinx.coroutines.flow.flowOf(
            com.sparkwave.walletatease.core.sync.SyncStatus(
                enabled = false,
                state = com.sparkwave.walletatease.core.sync.SyncStatus.State.IDLE,
                lastSyncAt = null,
                dirtyCount = 0,
                error = null,
                quarantinedCount = 0
            )
        )
        every { syncController.mergeChoice } returns kotlinx.coroutines.flow.MutableStateFlow(null)
        every { syncController.scheduleExpeditedSync() } just Runs
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkStatic(android.util.Log::class)
    }

    @Test
    fun settingsSetsFirstPasscodeWithoutCurrentPin() = runTest {
        every { pins.configured() } returns false
        every { pins.set(any()) } just Runs

        vm = SettingsViewModel(settings, charts, pins, syncController)

        // Open the PIN change dialog
        vm.editPin(PinChange(changing = true))
        assertTrue(vm.pin.value.setting)

        // Set new PIN
        vm.editPin(vm.pin.value.copy(next = "1234", confirm = "1234"))
        vm.changePin()
        advanceUntilIdle()
        repeat(20) { yield() }

        // Should have called set without verify
        verify(exactly = 1) { pins.set("1234") }
        verify(exactly = 0) { pins.verify(any()) }
        assertEquals(UiText.Res(R.string.settings_passcode_set), vm.pin.value.message)
    }

    @Test
    fun syncNowFailingWithNotSignedInMapsToSignedOutNowError() = runTest {
        every { pins.configured() } returns false
        coEvery { syncController.syncNow() } returns Result.failure(Exception("Not signed in"))

        vm = SettingsViewModel(settings, charts, pins, syncController)
        vm.syncNow()
        advanceUntilIdle()
        repeat(20) { yield() }

        val operation = vm.syncOperation.value
        assertTrue(operation is com.sparkwave.walletatease.feature.settings.SyncOperation.Error)
        val error = operation as com.sparkwave.walletatease.feature.settings.SyncOperation.Error
        assertEquals(UiText.Res(R.string.ledger_sync_error_signed_out_now), error.message)
    }

    @Test
    fun toggleSyncFailingWithNotSignedInMapsToSignedOutError() = runTest {
        every { pins.configured() } returns false
        coEvery { syncController.enable() } returns Result.failure(Exception("Not signed in"))

        vm = SettingsViewModel(settings, charts, pins, syncController)
        vm.toggleSync(true)
        advanceUntilIdle()
        repeat(20) { yield() }

        val operation = vm.syncOperation.value
        assertTrue(operation is com.sparkwave.walletatease.feature.settings.SyncOperation.Error)
        val error = operation as com.sparkwave.walletatease.feature.settings.SyncOperation.Error
        assertEquals(UiText.Res(R.string.ledger_sync_error_signed_out), error.message)
    }
}
