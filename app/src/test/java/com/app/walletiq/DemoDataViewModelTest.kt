package com.app.walletiq

import com.app.walletiq.core.demo.DemoDataSeeder
import com.app.walletiq.core.ui.UiText
import com.app.walletiq.feature.settings.sections.DemoDataViewModel
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class DemoDataViewModelTest {
    private class FakeSeeder(private val outcome: Result<Int>) : DemoDataSeeder {
        val calls = mutableListOf<Boolean>()
        override suspend fun seed(includeCollaboration: Boolean): Result<Int> {
            calls += includeCollaboration
            return outcome
        }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun unavailableWithoutSeeder() {
        val vm = DemoDataViewModel(Optional.empty())
        assertFalse(vm.available)
        vm.load(includeCollaboration = true)
        assertNull(vm.result.value)
    }

    @Test
    fun successReportsCountAndPassesCollaborationFlag() {
        val seeder = FakeSeeder(Result.success(24))
        val vm = DemoDataViewModel(Optional.of(seeder))
        assertTrue(vm.available)
        vm.load(includeCollaboration = true)
        assertEquals(listOf(true), seeder.calls)
        assertEquals(UiText.Res(R.string.settings_demo_data_done, listOf(24)), vm.result.value)
        assertFalse(vm.loading.value)
        vm.consumed()
        assertNull(vm.result.value)
    }

    @Test
    fun failureReportsFailed() {
        val vm = DemoDataViewModel(Optional.of(FakeSeeder(Result.failure(IllegalStateException("x")))))
        vm.load(includeCollaboration = false)
        assertEquals(UiText.Res(R.string.settings_demo_data_failed), vm.result.value)
    }
}
