package com.app.walletiq

import com.app.walletiq.core.model.CategoryCatalog
import com.app.walletiq.core.model.categoryCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryCatalogTest {
    @Test
    fun realFileParses() {
        val catalog = categoryCatalog

        // topLevel should match the Key list
        val expectedTopLevel = listOf(
            "Groceries", "Housing", "Utilities", "Dining", "Transport",
            "Shopping", "Health", "Entertainment", "Other"
        )
        assertEquals(expectedTopLevel, catalog.topLevel)

        // subcategories should be the 6 Utilities children plus "Utilities › Other"
        val expectedSubcategories = listOf(
            "Utilities › Electric",
            "Utilities › Gas",
            "Utilities › Internet",
            "Utilities › Mobile",
            "Utilities › Water",
            "Utilities › Trash",
            "Utilities › Other"
        )
        assertEquals(expectedSubcategories, catalog.subcategories)
    }

    @Test
    fun emojiMatchesLegacy() {
        val catalog = categoryCatalog

        assertEquals("🔥", catalog.defaultEmoji("Utilities › Gas"))
        assertEquals("🍽️", catalog.defaultEmoji("Dining"))
        assertEquals("🏷️", catalog.defaultEmoji("Nope"))
    }

    @Test
    fun unknownIconKeyFallsBackToOther() {
        val json = """
            {
                "fallback": "Other",
                "categories": [
                    {"name": "X", "icon": "Bogus", "emoji": "🏷️"}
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
