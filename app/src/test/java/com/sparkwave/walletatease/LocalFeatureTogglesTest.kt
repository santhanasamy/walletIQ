package com.sparkwave.walletatease

import android.content.SharedPreferences
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggle
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggleKeys
import com.sparkwave.walletatease.core.featuretoggle.LocalFeatureToggles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Tests for [LocalFeatureToggles]: JSON parsing, override persistence, and state flow emissions.
 */
class LocalFeatureTogglesTest {

    private lateinit var prefs: FakeSharedPreferences

    @After
    fun tearDown() {
        unmockkStatic(android.util.Log::class)
    }

    @Before
    fun setup() {
        mockkStatic(android.util.Log::class)
        every { android.util.Log.w(any(), any<String>()) } returns 0
        every { android.util.Log.e(any(), any(), any()) } returns 0
        prefs = FakeSharedPreferences()
    }

    @Test
    fun parsesDefaults() {
        val json = """
            {
              "toggles": [
                {
                  "key": "test_toggle",
                  "default": false,
                  "title": "Test Toggle",
                  "description": "A test toggle"
                }
              ]
            }
        """.trimIndent()
        val toggles = LocalFeatureToggles({ json }, prefs)

        val list = toggles.toggles.value
        assertEquals(1, list.size)

        val toggle = list[0]
        assertEquals("test_toggle", toggle.key)
        assertEquals("Test Toggle", toggle.title)
        assertEquals("A test toggle", toggle.description)
        assertEquals(false, toggle.default)
        assertEquals(false, toggle.enabled)
        assertEquals(false, toggle.overridden)
    }

    @Test
    fun setOverridesAndEmits() {
        val json = """
            {
              "toggles": [
                {
                  "key": "test_toggle",
                  "default": false,
                  "title": "Test Toggle",
                  "description": "A test toggle"
                }
              ]
            }
        """.trimIndent()
        val toggles = LocalFeatureToggles({ json }, prefs)

        // Set override
        toggles.set("test_toggle", true)

        // Verify isEnabled
        assertTrue(toggles.isEnabled("test_toggle"))

        // Verify state flow emission
        val list = toggles.toggles.value
        assertEquals(1, list.size)

        val toggle = list[0]
        assertEquals(true, toggle.enabled)
        assertEquals(true, toggle.overridden)

        // Verify persistence
        assertTrue(prefs.contains("test_toggle"))
        assertEquals(true, prefs.getBoolean("test_toggle", false))
    }

    @Test
    fun resetRestoresDefault() {
        val json = """
            {
              "toggles": [
                {
                  "key": "test_toggle",
                  "default": false,
                  "title": "Test Toggle",
                  "description": "A test toggle"
                }
              ]
            }
        """.trimIndent()
        val toggles = LocalFeatureToggles({ json }, prefs)

        // Set override
        toggles.set("test_toggle", true)
        assertTrue(toggles.isEnabled("test_toggle"))

        // Reset
        toggles.reset("test_toggle")

        // Verify restored to default
        assertFalse(toggles.isEnabled("test_toggle"))

        // Verify no longer overridden
        val toggle = toggles.toggles.value[0]
        assertFalse(toggle.overridden)
        assertEquals(false, toggle.enabled)

        // Verify removed from prefs
        assertFalse(prefs.contains("test_toggle"))
    }

    @Test
    fun resetAllClearsEveryOverride() {
        val json = """
            {
              "toggles": [
                {
                  "key": "toggle_1",
                  "default": false,
                  "title": "Toggle 1",
                  "description": "First toggle"
                },
                {
                  "key": "toggle_2",
                  "default": true,
                  "title": "Toggle 2",
                  "description": "Second toggle"
                }
              ]
            }
        """.trimIndent()
        val toggles = LocalFeatureToggles({ json }, prefs)

        // Set overrides
        toggles.set("toggle_1", true)
        toggles.set("toggle_2", false)
        assertTrue(prefs.contains("toggle_1"))
        assertTrue(prefs.contains("toggle_2"))

        // Reset all
        toggles.resetAll()

        // Verify all restored to defaults
        assertFalse(toggles.isEnabled("toggle_1"))
        assertTrue(toggles.isEnabled("toggle_2"))

        // Verify none overridden
        val list = toggles.toggles.value
        assertEquals(2, list.size)
        assertFalse(list[0].overridden)
        assertFalse(list[1].overridden)

        // Verify prefs cleared
        assertFalse(prefs.contains("toggle_1"))
        assertFalse(prefs.contains("toggle_2"))
    }

    @Test
    fun unknownKeyIsDisabled() {
        val json = """
            {
              "toggles": [
                {
                  "key": "test_toggle",
                  "default": false,
                  "title": "Test Toggle",
                  "description": "A test toggle"
                }
              ]
            }
        """.trimIndent()
        val toggles = LocalFeatureToggles({ json }, prefs)

        assertFalse(toggles.isEnabled("nope"))
        assertFalse(toggles.isEnabled("unknown_key"))
    }

    @Test
    fun malformedJsonGivesEmptyList() {
        val malformedJson = """
            {
              "toggles": [
                {
                  "key": "test_toggle",
                  "default": "not_a_boolean"
                }
              ]
            }
        """.trimIndent()
        val toggles = LocalFeatureToggles({ malformedJson }, prefs)

        val list = toggles.toggles.value
        assertEquals(0, list.size)
        assertFalse(toggles.isEnabled("test_toggle"))
    }

    @Test
    fun missingJsonGivesEmptyList() {
        val toggles = LocalFeatureToggles({ null }, prefs)

        val list = toggles.toggles.value
        assertEquals(0, list.size)
        assertFalse(toggles.isEnabled("any_key"))
    }

    @Test
    fun realAssetParses() {
        // Read feature_toggles.json from test resources (assets are in test resource path)
        val json = javaClass.classLoader?.getResourceAsStream("feature_toggles.json")
            ?.bufferedReader()
            ?.use { it.readText() }

        val toggles = LocalFeatureToggles({ json }, prefs)

        val list = toggles.toggles.value
        assertTrue("Expected at least one toggle in feature_toggles.json", list.isNotEmpty())

        val ledgerSwitcherToggle = list.firstOrNull { it.key == "ledger_switcher_fullscreen_v1" }
        assertTrue("Expected ledger_switcher_fullscreen_v1 toggle", ledgerSwitcherToggle != null)
        assertEquals(true, ledgerSwitcherToggle?.default)
        assertEquals(true, ledgerSwitcherToggle?.enabled)

        val accountLinkToggle = list.firstOrNull { it.key == FeatureToggleKeys.ACCOUNT_LINK_NOTICE }
        assertTrue("Expected account_link_notice toggle", accountLinkToggle != null)
        assertEquals(true, accountLinkToggle?.default)
    }

    /**
     * In-memory fake SharedPreferences for testing.
     */
    private class FakeSharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun contains(key: String): Boolean = data.containsKey(key)

        override fun getBoolean(key: String, defValue: Boolean): Boolean {
            return data[key] as? Boolean ?: defValue
        }

        override fun edit(): SharedPreferences.Editor = FakeEditor()

        // Unused methods
        override fun getAll(): MutableMap<String, *> = data
        override fun getString(key: String, defValue: String?): String? = data[key] as? String ?: defValue
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = data[key] as? MutableSet<String> ?: defValues
        override fun getInt(key: String, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private inner class FakeEditor : SharedPreferences.Editor {
            private val edits = mutableMapOf<String, Any?>()

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor {
                edits[key] = value
                return this
            }

            override fun remove(key: String): SharedPreferences.Editor {
                edits[key] = null
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                data.clear()
                return this
            }

            override fun apply() {
                edits.forEach { (key, value) ->
                    if (value == null) {
                        data.remove(key)
                    } else {
                        data[key] = value
                    }
                }
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            // Unused methods
            override fun putString(key: String, value: String?): SharedPreferences.Editor = this
            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String, value: Int): SharedPreferences.Editor = this
            override fun putLong(key: String, value: Long): SharedPreferences.Editor = this
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = this
        }
    }
}
