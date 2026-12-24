package com.app.walletiq

import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.feature.budget.components.BudgetSection
import com.app.walletiq.feature.budget.components.budgetSections
import com.app.walletiq.feature.categories.components.categoryGlyph
import com.app.walletiq.feature.categories.orderedCategories
import org.junit.Assert.*
import org.junit.Test

class BudgetSectionsTest {

    @Test
    fun utilitiesChildrenGroupUnderUtilities() {
        val names = listOf(
            "Groceries",
            "Utilities",
            "Utilities › Electric",
            "Utilities › Gas",
            "Utilities › Water"
        )
        val sections = budgetSections(names)
        val utilitiesSection = sections.find { it.parent == "Utilities" }
        assertNotNull(utilitiesSection)
        // Assert exact order in catalog order
        assertEquals(
            listOf("Utilities › Electric", "Utilities › Gas", "Utilities › Water"),
            utilitiesSection?.children
        )
    }

    @Test
    fun topLevelCategoryWithNoChildrenIsOwnSection() {
        val names = listOf("Groceries", "Dining")
        val sections = budgetSections(names)
        assertEquals(2, sections.size)
        val groceriesSection = sections.find { it.parent == "Groceries" }
        assertNotNull(groceriesSection)
        assertTrue(groceriesSection?.children?.isEmpty() == true)
        val diningSection = sections.find { it.parent == "Dining" }
        assertNotNull(diningSection)
        assertTrue(diningSection?.children?.isEmpty() == true)
    }

    @Test
    fun childWhoseParentIsMissingStillGroups() {
        val names = listOf(
            "Groceries",
            "Utilities › Electric",
            "Utilities › Gas"
        )
        val sections = budgetSections(names)
        val utilitiesSection = sections.find { it.parent == "Utilities" }
        assertNotNull(utilitiesSection)
        assertEquals(2, utilitiesSection?.children?.size)
        assertTrue(utilitiesSection?.children?.contains("Utilities › Electric") == true)
        assertTrue(utilitiesSection?.children?.contains("Utilities › Gas") == true)
    }

    @Test
    fun customParentWithCustomChildrenGroups() {
        val names = listOf(
            "Groceries",
            "CustomParent",
            "CustomParent › Child1",
            "CustomParent › Child2"
        )
        val sections = budgetSections(names)
        val customSection = sections.find { it.parent == "CustomParent" }
        assertNotNull(customSection)
        assertEquals(2, customSection?.children?.size)
        assertTrue(customSection?.children?.contains("CustomParent › Child1") == true)
        assertTrue(customSection?.children?.contains("CustomParent › Child2") == true)
    }

    @Test
    fun overallOrderMatchesOrderedCategories() {
        val names = listOf(
            "Transport",
            "Groceries",
            "Utilities › Electric",
            "Dining",
            "Utilities"
        )
        val sections = budgetSections(names)
        val ordered = orderedCategories(names)

        // Assert section order matches orderedCategories
        val expectedParents = ordered.map { it.substringBefore(" › ") }.distinct()
        val actualParents = sections.map { it.parent }
        assertEquals(expectedParents, actualParents)

        // Also verify children order within each section matches orderedCategories
        val utilitiesSection = sections.find { it.parent == "Utilities" }!!
        val expectedUtilitiesChildren = ordered.filter { it.startsWith("Utilities › ") }
        assertEquals(expectedUtilitiesChildren, utilitiesSection.children)
    }

    @Test
    fun categoryGlyphMapsAllUtilities() {
        assertEquals(AppGlyph.Utilities, categoryGlyph("Utilities"))
        assertEquals(AppGlyph.Electric, categoryGlyph("Utilities › Electric"))
        assertEquals(AppGlyph.Gas, categoryGlyph("Utilities › Gas"))
        assertEquals(AppGlyph.Internet, categoryGlyph("Utilities › Internet"))
        assertEquals(AppGlyph.Mobile, categoryGlyph("Utilities › Mobile"))
        assertEquals(AppGlyph.Water, categoryGlyph("Utilities › Water"))
        assertEquals(AppGlyph.Trash, categoryGlyph("Utilities › Trash"))
    }

    @Test
    fun categoryGlyphNullForNonGlyphCategories() {
        assertNull(categoryGlyph("Groceries"))
        assertNull(categoryGlyph("Unknown"))
    }
}
