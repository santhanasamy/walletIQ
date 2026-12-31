package com.sparkwave.walletatease.feature.settings.apptoggles

import androidx.lifecycle.ViewModel
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggle
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggles
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * ViewModel for the App Toggles page. Exposes the list of toggles and delegates set/reset to [FeatureToggles].
 */
@HiltViewModel
internal class FeatureTogglesViewModel @Inject constructor(
    private val featureToggles: FeatureToggles
) : ViewModel() {

    val toggles: StateFlow<List<FeatureToggle>> = featureToggles.toggles

    fun set(key: String, enabled: Boolean) {
        featureToggles.set(key, enabled)
    }

    fun resetAll() {
        featureToggles.resetAll()
    }
}
