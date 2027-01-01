package com.sparkwave.walletatease.core.featuretoggle

import kotlinx.coroutines.flow.StateFlow

/**
 * Keys for feature toggles. Used to query [FeatureToggles.isEnabled].
 */
internal object FeatureToggleKeys {
    const val LEDGER_SWITCHER_FULLSCREEN_V1 = "ledger_switcher_fullscreen_v1"
    const val ONBOARDING_FIGMA_STYLE = "onboarding_figma_style"
    const val ACCOUNT_LINK_NOTICE = "account_link_notice"
}

/**
 * Feature toggles interface: provides the current list of toggles and methods to override defaults.
 */
internal interface FeatureToggles {
    /**
     * All toggles with their current enabled state and override status.
     */
    val toggles: StateFlow<List<FeatureToggle>>

    /**
     * Returns true if the toggle with [key] is enabled, or false if the key is unknown.
     */
    fun isEnabled(key: String): Boolean

    /**
     * Sets the toggle [key] to [enabled]. The override is persisted.
     */
    fun set(key: String, enabled: Boolean)

    /**
     * Removes the override for [key], reverting to the default value.
     */
    fun reset(key: String)

    /**
     * Removes all overrides, reverting every toggle to its default.
     */
    fun resetAll()
}
