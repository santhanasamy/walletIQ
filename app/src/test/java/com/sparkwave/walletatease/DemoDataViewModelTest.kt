package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.demo.DemoDataSeeder
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.settings.sections.DemoDataViewModel
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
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
        override suspend fun isLoaded(): Boolean = false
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

    @Test
    fun stateTransitionsIdleToLoadingToDone() {
        val seeder = FakeSeeder(Result.success(10))
        val vm = DemoDataViewModel(Optional.of(seeder))
        // Initial state: idle
        assertFalse(vm.loading.value)
        assertNull(vm.result.value)
        // After load: loading
        vm.load(includeCollaboration = false)
        // With UnconfinedTestDispatcher, coroutine completes immediately
        assertFalse(vm.loading.value)
        assertEquals(UiText.Res(R.string.settings_demo_data_done, listOf(10)), vm.result.value)
    }

    @Test
    fun stateTransitionsIdleToLoadingToFailed() {
        val seeder = FakeSeeder(Result.failure(RuntimeException("test")))
        val vm = DemoDataViewModel(Optional.of(seeder))
        // Initial state: idle
        assertFalse(vm.loading.value)
        assertNull(vm.result.value)
        // After load: loading then failed
        vm.load(includeCollaboration = false)
        assertFalse(vm.loading.value)
        assertEquals(UiText.Res(R.string.settings_demo_data_failed), vm.result.value)
    }

    @Test
    fun concurrentCallWhileLoadingDoesNotSeedTwice() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        // Create a seeder that delays to simulate slow work
        val seeder = object : DemoDataSeeder {
            var callCount = 0
            override suspend fun isLoaded(): Boolean = false
            override suspend fun seed(includeCollaboration: Boolean): Result<Int> {
                callCount++
                delay(100) // Simulate work
                return Result.success(5)
            }
        }
        val vm = DemoDataViewModel(Optional.of(seeder))
        // First call
        vm.load(includeCollaboration = false)
        assertTrue(vm.loading.value)
        // Second call while loading
        vm.load(includeCollaboration = false)
        // Still loading
        assertTrue(vm.loading.value)
        // Let both complete
        advanceUntilIdle()
        // Should have only called seed once
        assertEquals(1, seeder.callCount)
        assertFalse(vm.loading.value)
        assertEquals(UiText.Res(R.string.settings_demo_data_done, listOf(5)), vm.result.value)
    }

    @Test
    fun secondCallAfterCompletionCanSeedAgain() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val seeder = FakeSeeder(Result.success(3))
        val vm = DemoDataViewModel(Optional.of(seeder))
        // First load
        vm.load(includeCollaboration = false)
        advanceUntilIdle()
        assertEquals(1, seeder.calls.size)
        assertFalse(vm.loading.value)
        // Consume result
        vm.consumed()
        // Second load after completion (should work)
        vm.load(includeCollaboration = true)
        advanceUntilIdle()
        // Should have called seed twice total (second call is legitimate)
        assertEquals(2, seeder.calls.size)
        assertEquals(listOf(false, true), seeder.calls)
        assertFalse(vm.loading.value)
    }

    @Test
    fun isLoadedTrueReturnsAlreadyLoadedWithoutSeeding() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val seeder = object : DemoDataSeeder {
            var seedCalls = 0
            override suspend fun isLoaded(): Boolean = true
            override suspend fun seed(includeCollaboration: Boolean): Result<Int> {
                seedCalls++
                return Result.success(10)
            }
        }
        val vm = DemoDataViewModel(Optional.of(seeder))
        vm.load(includeCollaboration = false)
        advanceUntilIdle()
        // Should not call seed
        assertEquals(0, seeder.seedCalls)
        assertEquals(UiText.Res(R.string.settings_demo_data_already_loaded), vm.result.value)
        assertFalse(vm.loading.value)
    }

    @Test
    fun isLoadedThrowsReportsFailed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val seeder = object : DemoDataSeeder {
            override suspend fun isLoaded(): Boolean {
                throw IllegalStateException("Database error")
            }
            override suspend fun seed(includeCollaboration: Boolean): Result<Int> {
                return Result.success(10)
            }
        }
        val vm = DemoDataViewModel(Optional.of(seeder))
        vm.load(includeCollaboration = false)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.settings_demo_data_failed), vm.result.value)
        assertFalse(vm.loading.value)
    }
}
