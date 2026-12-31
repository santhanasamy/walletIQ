package com.sparkwave.walletatease.core.featuretoggle

/**
 * A feature toggle: its key, presentation strings, default state, current enabled state
 * and whether the user has overridden the default.
 */
internal data class FeatureToggle(
    val key: String,
    val title: String,
    val description: String,
    val default: Boolean,
    val enabled: Boolean,
    val overridden: Boolean
)
