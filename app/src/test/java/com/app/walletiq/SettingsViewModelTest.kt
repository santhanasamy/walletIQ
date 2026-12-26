package com.app.walletiq

import com.app.walletiq.core.data.PinStore
import com.app.walletiq.core.data.SettingsRepository
import com.app.walletiq.core.domain.repository.ChartPreferences
import com.app.walletiq.core.ui.UiText
import com.app.walletiq.feature.settings.PinChange
import com.app.walletiq.feature.settings.SettingsViewModel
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
    private lateinit var syncController: com.app.walletiq.core.sync.SyncController
    private lateinit var vm: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        settings = mockk<SettingsRepository>(relaxed = true)
        charts = mockk<ChartPreferences>(relaxed = true)
        pins = mockk(relaxed = false)
        syncController = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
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
}
