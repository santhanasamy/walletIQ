package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.featuretoggle.FeatureToggle
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggles
import com.sparkwave.walletatease.feature.settings.apptoggles.FeatureTogglesViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests for [FeatureTogglesViewModel]: delegation to [FeatureToggles].
 */
class FeatureTogglesViewModelTest {

    @Test
    fun setDelegates() {
        val fake = FakeFeatureToggles()
        val vm = FeatureTogglesViewModel(fake)

        vm.set("test_key", true)

        assertEquals(listOf("test_key" to true), fake.setCalls)
    }

    @Test
    fun resetAllDelegates() {
        val fake = FakeFeatureToggles()
        val vm = FeatureTogglesViewModel(fake)

        vm.resetAll()

        assertEquals(1, fake.resetAllCalls)
    }

    @Test
    fun togglesFlowExposed() {
        val fake = FakeFeatureToggles()
        val vm = FeatureTogglesViewModel(fake)

        // Update the fake's flow
        fake.updateToggles(
            listOf(
                FeatureToggle(
                    key = "test",
                    title = "Test",
                    description = "Test toggle",
                    default = false,
                    enabled = true,
                    overridden = true
                )
            )
        )

        // Verify ViewModel exposes the same flow
        val toggles = vm.toggles.value
        assertEquals(1, toggles.size)
        assertEquals("test", toggles[0].key)
        assertEquals(true, toggles[0].enabled)
        assertEquals(true, toggles[0].overridden)
    }

    private class FakeFeatureToggles : FeatureToggles {
        private val _toggles = MutableStateFlow<List<FeatureToggle>>(emptyList())
        override val toggles: StateFlow<List<FeatureToggle>> = _toggles

        val setCalls = mutableListOf<Pair<String, Boolean>>()
        var resetAllCalls = 0

        fun updateToggles(list: List<FeatureToggle>) {
            _toggles.value = list
        }

        override fun isEnabled(key: String): Boolean {
            return _toggles.value.firstOrNull { it.key == key }?.enabled ?: false
        }

        override fun set(key: String, enabled: Boolean) {
            setCalls += key to enabled
        }

        override fun reset(key: String) {
            // Not tested in ViewModel test
        }

        override fun resetAll() {
            resetAllCalls++
        }
    }
}
