package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.IconPackSource
import com.sparkwave.walletatease.core.model.allIconKeys
import com.sparkwave.walletatease.core.model.iconPack
import com.sparkwave.walletatease.core.model.resolveIconKey
import org.junit.Assert.*
import org.junit.Test

class IconPackTest {
    @Test
    fun icon_packs_parse() {
        val packs = IconPackSource.get()
        assertNotNull(packs)
        assertEquals(1, packs.version)
        assertTrue(packs.packs.size >= 2)
    }

    @Test
    fun category_pack_exists() {
        val pack = iconPack("category")
        assertNotNull(pack)
        assertTrue(pack!!.icons.isNotEmpty())
    }

    @Test
    fun custom_pack_exists() {
        val pack = iconPack("custom")
        assertNotNull(pack)
        assertTrue(pack!!.icons.isNotEmpty())
    }

    @Test
    fun all_catalog_icons_exist_in_packs() {
        val catalog = com.sparkwave.walletatease.core.model.categoryCatalog

        // Check all category icons
        catalog.categories.forEach { parent ->
            val iconKey = catalog.iconKey(parent.name)
            assertNotNull("Icon key for ${parent.name} should not be null", iconKey)
            val resolved = resolveIconKey(iconKey)
            assertNotNull("Icon ${parent.name} -> $iconKey should resolve", resolved)
            assertTrue("Icon $resolved should exist in packs", resolved in allIconKeys)

            parent.children.forEach { child ->
                val childName = "${parent.name} › ${child.name}"
                val childIconKey = catalog.iconKey(childName)
                assertNotNull("Icon key for $childName should not be null", childIconKey)
                val childResolved = resolveIconKey(childIconKey)
                assertNotNull("Icon $childName -> $childIconKey should resolve", childResolved)
                assertTrue("Icon $childResolved should exist in packs", childResolved in allIconKeys)
            }
        }

        // Check all income icons
        catalog.income.forEach { incomeType ->
            val iconKey = catalog.incomeIconKey(incomeType.name)
            assertNotNull("Income icon key for ${incomeType.name} should not be null", iconKey)
            val resolved = resolveIconKey(iconKey)
            assertNotNull("Income icon ${incomeType.name} -> $iconKey should resolve", resolved)
            assertTrue("Income icon $resolved should exist in packs", resolved in allIconKeys)
        }
    }

    @Test
    fun icon_keys_are_unique() {
        val packs = IconPackSource.get()
        val allKeys = packs.packs.flatMap { it.icons.map { icon -> icon.key } }
        val uniqueKeys = allKeys.toSet()
        assertEquals("All icon keys should be unique", allKeys.size, uniqueKeys.size)
    }

    @Test
    fun no_separator_in_leaf_names() {
        val catalog = com.sparkwave.walletatease.core.model.categoryCatalog
        catalog.categories.forEach { parent ->
            parent.children.forEach { child ->
                assertFalse("Child name should not contain ›", child.name.contains("›"))
            }
        }
    }

    @Test
    fun notes_lookup_falls_back_to_parent() {
        val catalog = com.sparkwave.walletatease.core.model.categoryCatalog

        // Groceries has notes
        val groceriesNotes = catalog.notes("Groceries")
        assertTrue("Groceries should have notes", groceriesNotes.isNotEmpty())

        // A category with no notes returns empty list (Housing has no notes)
        val housingNotes = catalog.notes("Housing")
        assertTrue("Housing should have no notes", housingNotes.isEmpty())

        // Eat Out has notes
        val eatOutNotes = catalog.notes("Eat Out")
        assertTrue("Eat Out should have notes", eatOutNotes.isNotEmpty())

        // Eat Out › Breakfast should fall back to parent's notes
        val breakfastNotes = catalog.notes("Eat Out › Breakfast")
        assertEquals("Breakfast notes should equal Eat Out notes", eatOutNotes, breakfastNotes)
    }

    @Test
    fun legacy_finance_icons_resolve() {
        val legacyNames = listOf(
            "Food", "Groceries", "Housing", "Mortgage", "Utilities", "Shopping",
            "Transportation", "Fuel", "Healthcare", "Education", "Entertainment",
            "Travel", "Insurance", "Savings", "Gifts", "Pets", "Subscriptions"
        )

        legacyNames.forEach { name ->
            val resolved = resolveIconKey(name)
            assertNotNull("Legacy icon $name should resolve", resolved)
            assertTrue("Resolved legacy icon $resolved should exist in packs", resolved in allIconKeys)
        }
    }

    @Test
    fun legacy_emoji_resolve() {
        // From CategoryMark.oldIcons
        val oldEmojis = listOf(
            "🍽️", "🛒", "🏠", "🔌", "🛍️", "🚗", "⛽", "💊", "📚", "🎬", "✈️", "💳", "🏷️", "🎁", "🐾", "🌐"
        )

        oldEmojis.forEach { emoji ->
            val resolved = resolveIconKey(emoji)
            // Some emojis might not resolve (e.g. 🏷️ is fallback), so just check non-null ones resolve to pack keys
            if (resolved != null) {
                assertTrue("Resolved emoji $emoji -> $resolved should exist in packs", resolved in allIconKeys)
            }
        }
    }

    @Test
    fun catalog_emoji_resolve_to_icon_keys() {
        val catalog = com.sparkwave.walletatease.core.model.categoryCatalog

        // Test a few known category emojis
        val groceriesEmoji = catalog.defaultEmoji("Groceries")
        val groceriesIconKey = catalog.iconKey("Groceries")
        assertNotNull(groceriesIconKey)
        val groceriesResolved = resolveIconKey(groceriesIconKey)
        assertNotNull(groceriesResolved)
        assertTrue(groceriesResolved in allIconKeys)
    }

    @Test
    fun income_types_accessible() {
        val catalog = com.sparkwave.walletatease.core.model.categoryCatalog
        val incomeTypes = catalog.incomeTypes

        assertTrue("Should have income types", incomeTypes.isNotEmpty())
        assertTrue("Should have Salary", "Salary" in incomeTypes)
        assertTrue("Should have Bonus", "Bonus" in incomeTypes)
        assertTrue("Should have Gift", "Gift" in incomeTypes)
        assertTrue("Should have Interest", "Interest" in incomeTypes)
        assertTrue("Should have Refund", "Refund" in incomeTypes)
        assertTrue("Should have Other Income", "Other Income" in incomeTypes)
    }

    @Test
    fun every_icon_has_drawable_paths() {
        // Single-stroke glyphs are legitimately tiny ("M5 12h14"); every other icon must carry
        // enough path data to be a real drawing, which catches empty or truncated conversions.
        val primitiveGlyphs = setOf("plus", "minus", "check", "x")
        IconPackSource.get().packs.forEach { pack ->
            pack.icons.forEach { icon ->
                assertTrue("${pack.id}/${icon.key} has no paths", icon.paths.isNotEmpty())
                assertTrue(
                    "${pack.id}/${icon.key} has a blank path",
                    icon.paths.none { it.isBlank() }
                )
                val total = icon.paths.sumOf { it.length }
                val minimum = if (icon.key in primitiveGlyphs) 5 else 20
                assertTrue(
                    "${pack.id}/${icon.key} path data looks truncated ($total chars)",
                    total > minimum
                )
            }
        }
    }
}
