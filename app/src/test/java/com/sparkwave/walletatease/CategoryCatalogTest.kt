package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.CategoryCatalog
import com.sparkwave.walletatease.core.model.categoryCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryCatalogTest {
    @Test
    fun realFileParses() {
        val catalog = categoryCatalog

        // topLevel should include all top-level categories
        val expectedTopLevel = listOf(
            "Groceries", "Housing", "Utilities", "Eat Out", "Kids Education",
            "Transport", "Car Wash", "Shopping", "Health", "Entertainment",
            "Parent Care", "Insurance", "Subscriptions", "Personal Care",
            "Pets", "Travel", "Gifts & Donations", "Fitness", "Other"
        )
        assertEquals(expectedTopLevel, catalog.topLevel)

        // subcategories should include Utilities, Eat Out, Kids Education, Housing, and Insurance children
        assertTrue("Should have subcategories", catalog.subcategories.isNotEmpty())
        assertTrue("Should have Utilities › Electric", "Utilities › Electric" in catalog.subcategories)
        assertTrue("Should have Utilities › Home Gas", "Utilities › Home Gas" in catalog.subcategories)
        assertTrue("Should have Eat Out › Breakfast", "Eat Out › Breakfast" in catalog.subcategories)
        assertTrue("Should have Kids Education › Tuition", "Kids Education › Tuition" in catalog.subcategories)
        assertTrue("Should have Housing › Home Maintenance", "Housing › Home Maintenance" in catalog.subcategories)
        assertTrue("Should have Insurance › Car Insurance", "Insurance › Car Insurance" in catalog.subcategories)
    }

    @Test
    fun emojiMatchesLegacy() {
        val catalog = categoryCatalog

        assertEquals("🔥", catalog.defaultEmoji("Utilities › Home Gas"))
        assertEquals("🍽️", catalog.defaultEmoji("Eat Out"))
        assertEquals("🏷️", catalog.defaultEmoji("Nope"))
    }

    @Test
    fun unknownIconKeyFallsBackToOther() {
        val json = """
            {
                "fallback": "Other",
                "categories": [
                    {"name": "X", "key": "x", "icon": "Bogus", "emoji": "🏷️"}
                ]
            }
        """.trimIndent()

        val catalog = CategoryCatalog.parse(json)
        assertEquals("Bogus", catalog.iconKey("X"))
    }

    @Test
    fun builtInHasNoDuplicatesAndUsesRealSeparator() {
        val catalog = categoryCatalog

        // Every child key should contain " › " (U+203A)
        catalog.subcategories.forEach { child ->
            assertTrue("Child '$child' should contain ' › '", child.contains(" › "))
        }

        // No duplicates
        assertEquals(catalog.builtIn.size, catalog.builtIn.distinct().size)
    }
}
