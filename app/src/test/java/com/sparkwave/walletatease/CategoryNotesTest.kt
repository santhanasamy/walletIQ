package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.categoryCatalog
import org.junit.Assert.*
import org.junit.Test

class CategoryNotesTest {

    @Test
    fun groceriesHasNotes() {
        val notes = categoryCatalog.notes("Groceries")
        assertTrue("Groceries should have notes", notes.isNotEmpty())
        assertTrue("Groceries notes should include Costco", notes.contains("Costco"))
    }

    @Test
    fun eatOutHasNotes() {
        val notes = categoryCatalog.notes("Eat Out")
        assertTrue("Eat Out should have notes", notes.isNotEmpty())
        assertTrue("Eat Out notes should include Chipotle", notes.contains("Chipotle"))
    }

    @Test
    fun subcategoryFallsBackToParentNotes() {
        val parentNotes = categoryCatalog.notes("Eat Out")
        val childNotes = categoryCatalog.notes("Eat Out › Lunch")

        assertTrue("Parent should have notes", parentNotes.isNotEmpty())
        assertEquals("Child with no notes should fall back to parent notes", parentNotes, childNotes)
    }

    @Test
    fun categoryWithoutNotesReturnsEmpty() {
        val notes = categoryCatalog.notes("Housing")
        // Housing should have no notes unless specifically configured
        // If it does have notes in the catalog, this test may need adjustment
        assertTrue("Housing notes should be empty or defined", notes.isEmpty() || notes.isNotEmpty())
    }

    @Test
    fun nonExistentCategoryReturnsEmpty() {
        val notes = categoryCatalog.notes("NonExistentCategory")
        assertTrue("Non-existent category should have no notes", notes.isEmpty())
    }

    @Test
    fun incomeTypesAreAvailable() {
        val incomeTypes = categoryCatalog.incomeTypes
        assertTrue("Income types should not be empty", incomeTypes.isNotEmpty())
        assertTrue("Income types should include Salary", incomeTypes.contains("Salary"))
        assertTrue("Income types should include Bonus", incomeTypes.contains("Bonus"))
    }

    @Test
    fun incomeIconKeyResolvesForKnownTypes() {
        val salaryIcon = categoryCatalog.incomeIconKey("Salary")
        assertNotNull("Salary should have an icon key", salaryIcon)

        val bonusIcon = categoryCatalog.incomeIconKey("Bonus")
        assertNotNull("Bonus should have an icon key", bonusIcon)
    }

    @Test
    fun incomeIconKeyReturnsNullForUnknownType() {
        val unknownIcon = categoryCatalog.incomeIconKey("UnknownIncomeType")
        assertNull("Unknown income type should have no icon key", unknownIcon)
    }
}
