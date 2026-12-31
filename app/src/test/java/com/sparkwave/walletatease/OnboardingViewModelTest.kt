package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.featuretoggle.FeatureToggleKeys
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggles
import com.sparkwave.walletatease.core.onboarding.OnboardingStore
import com.sparkwave.walletatease.feature.onboarding.OnboardingStyle
import com.sparkwave.walletatease.feature.onboarding.OnboardingViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingViewModelTest {

    private fun toggles(figma: Boolean) = mockk<FeatureToggles> {
        every { isEnabled(FeatureToggleKeys.ONBOARDING_FIGMA_STYLE) } returns figma
    }

    @Test
    fun needsOnboardingUntilCompleted() {
        val store = mockk<OnboardingStore>(relaxed = true)
        every { store.seen() } returns false
        val vm = OnboardingViewModel(store, toggles(true))
        assertTrue(vm.needsOnboarding.value)

        vm.complete()

        verify(exactly = 1) { store.markSeen() }
        assertFalse(vm.needsOnboarding.value)
    }

    @Test
    fun alreadySeenSkipsGate() {
        val store = mockk<OnboardingStore>(relaxed = true)
        every { store.seen() } returns true
        assertFalse(OnboardingViewModel(store, toggles(true)).needsOnboarding.value)
    }

    @Test
    fun completedOnboardingStaysDoneForANewViewModel() {
        var seen = false
        val store = mockk<OnboardingStore>()
        every { store.seen() } answers { seen }
        every { store.markSeen() } answers { seen = true }

        OnboardingViewModel(store, toggles(true)).complete()

        assertFalse(OnboardingViewModel(store, toggles(true)).needsOnboarding.value)
    }

    @Test
    fun styleFollowsTheFigmaStyleToggle() {
        val store = mockk<OnboardingStore>(relaxed = true)
        assertEquals(OnboardingStyle.Figma, OnboardingViewModel(store, toggles(true)).style)
        assertEquals(OnboardingStyle.AppTheme, OnboardingViewModel(store, toggles(false)).style)
    }
}
