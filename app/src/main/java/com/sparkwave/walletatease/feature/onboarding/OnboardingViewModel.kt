package com.sparkwave.walletatease.feature.onboarding

import androidx.lifecycle.ViewModel
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggleKeys
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggles
import com.sparkwave.walletatease.core.onboarding.OnboardingStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Drives the one-time onboarding gate shown after unlock and the Terms gate. */
@HiltViewModel
internal class OnboardingViewModel @Inject constructor(
    private val store: OnboardingStore,
    private val toggles: FeatureToggles
) : ViewModel() {
    private val _needsOnboarding = MutableStateFlow(!store.seen())
    val needsOnboarding: StateFlow<Boolean> = _needsOnboarding.asStateFlow()

    /** Figma prototype colours (toggle on, the default) or the app theme (toggle off). */
    val style: OnboardingStyle
        get() = if (toggles.isEnabled(FeatureToggleKeys.ONBOARDING_FIGMA_STYLE)) OnboardingStyle.Figma
        else OnboardingStyle.AppTheme

    /** Skip and Start both end onboarding for good. */
    fun complete() {
        store.markSeen()
        _needsOnboarding.value = false
    }
}
