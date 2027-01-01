package com.sparkwave.walletatease.core.featuretoggle

import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Local feature toggles implementation: reads definitions from JSON and stores overrides in SharedPreferences.
 *
 * @param json Supplies the JSON text (from assets, lazily). Malformed or missing JSON gives an empty list.
 * @param prefs SharedPreferences file `feature_toggles`. Each key holds a boolean override.
 */
internal class LocalFeatureToggles(
    json: () -> String?,
    private val prefs: SharedPreferences
) : FeatureToggles {

    @Serializable
    private data class ToggleDefinition(
        val key: String,
        val default: Boolean,
        val title: String,
        val description: String
    )

    @Serializable
    private data class TogglesRoot(@SerialName("toggles") val toggles: List<ToggleDefinition>)

    private val jsonParser = Json { ignoreUnknownKeys = true }
    private val definitions: List<ToggleDefinition> by lazy {
        val text = json()
        if (text == null) {
            Log.w("FeatureToggles", "Missing feature_toggles.json")
            emptyList()
        } else {
            try {
                jsonParser.decodeFromString<TogglesRoot>(text).toggles
            } catch (e: Exception) {
                Log.e("FeatureToggles", "Malformed feature_toggles.json", e)
                emptyList()
            }
        }
    }

    private val _toggles = MutableStateFlow(computeToggles())
    override val toggles: StateFlow<List<FeatureToggle>> = _toggles.asStateFlow()

    override fun isEnabled(key: String): Boolean {
        val definition = definitions.firstOrNull { it.key == key } ?: return false
        return prefs.getBoolean(key, definition.default)
    }

    override fun set(key: String, enabled: Boolean) {
        prefs.edit().putBoolean(key, enabled).apply()
        _toggles.value = computeToggles()
    }

    override fun reset(key: String) {
        prefs.edit().remove(key).apply()
        _toggles.value = computeToggles()
    }

    override fun resetAll() {
        prefs.edit().clear().apply()
        _toggles.value = computeToggles()
    }

    private fun computeToggles(): List<FeatureToggle> {
        return definitions.map { def ->
            val overridden = prefs.contains(def.key)
            val enabled = prefs.getBoolean(def.key, def.default)
            FeatureToggle(
                key = def.key,
                title = def.title,
                description = def.description,
                default = def.default,
                enabled = enabled,
                overridden = overridden
            )
        }
    }
}
