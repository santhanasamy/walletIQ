package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.allIconKeys
import com.sparkwave.walletatease.feature.categories.components.markIconKey
import org.junit.Assert.*
import org.junit.Test

class CategoryMarkTest {

    @Test
    fun assigned_pack_key_is_used() {
        // If assigned is a valid pack key, use it
        val result = markIconKey(assigned = "shopping-cart", override = null, category = "Groceries")
        assertEquals("shopping-cart", result)
        assertTrue("Result should be in pack", result in allIconKeys)
    }

    @Test
    fun assigned_legacy_name_resolves_to_pack_key() {
        // Legacy financeIcons name "Food" should resolve to pack key
        val result = markIconKey(assigned = "Food", override = null, category = "Eat Out")
        assertNotNull(result)
        assertTrue("Result should be in pack", result in allIconKeys)
    }

    @Test
    fun assigned_legacy_emoji_resolves_to_pack_key() {
        // Old emoji "🍽️" should resolve to pack key
        val result = markIconKey(assigned = "🍽️", override = null, category = "CustomDining")
        assertNotNull(result)
        assertTrue("Result should be in pack", result in allIconKeys)
    }

    @Test
    fun override_is_used_when_assigned_is_null() {
        // Override should be used when assigned is null
        val result = markIconKey(assigned = null, override = "tag", category = "SomeCategory")
        assertEquals("tag", result)
    }

    @Test
    fun catalog_default_icon_is_used() {
        // When no assigned or override, use catalog default
        val result = markIconKey(assigned = null, override = null, category = "Groceries")
        assertNotNull(result)
        assertTrue("Result should be in pack", result in allIconKeys)
    }

    @Test
    fun subcategory_uses_catalog_default() {
        // Subcategory should use its catalog default
        val result = markIconKey(assigned = null, override = null, category = "Utilities › Electric")
        assertNotNull(result)
        assertTrue("Result should be in pack", result in allIconKeys)
    }

    @Test
    fun fallback_to_tag_when_nothing_resolves() {
        // Unknown category with no assigned/override falls back to "tag"
        val result = markIconKey(assigned = null, override = null, category = "UnknownCategory")
        assertEquals("tag", result)
    }

    @Test
    fun override_takes_precedence_over_assigned() {
        // Override should take precedence when both are present
        val result = markIconKey(assigned = "shopping-cart", override = "house", category = "Groceries")
        assertEquals("house", result)
    }
}
